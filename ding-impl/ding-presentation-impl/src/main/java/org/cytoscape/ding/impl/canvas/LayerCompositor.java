package org.cytoscape.ding.impl.canvas;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

/*
 * #%L
 * Cytoscape Ding View/Presentation Impl (ding-presentation-impl)
 * $Id:$
 * $HeadURL:$
 * %%
 * Copyright (C) 2006 - 2026 The Cytoscape Consortium
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as
 * published by the Free Software Foundation, either version 2.1 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Lesser Public License for more details.
 *
 * You should have received a copy of the GNU General Lesser Public
 * License along with this program.  If not, see
 * <http://www.gnu.org/licenses/lgpl-2.1.html>.
 * #L%
 */

/**
 * Draws layer images onto a destination image, bottom to top. Large images are split into horizontal
 * bands that are composited on separate threads; each band draws through its own clip, so every pixel
 * gets exactly the same operations, in the same order, as when compositing on one thread.
 */
public final class LayerCompositor {

	/**
	 * Images with fewer pixels than this per band are composited on the calling thread,
	 * below that the task overhead outweighs the work. Set -Dding.compositeBands=1 to always use one thread.
	 */
	static final long MIN_PIXELS_PER_BAND = 250_000;
	static final int MAX_BANDS = Math.max(1, Integer.getInteger("ding.compositeBands", PaintExecutors.CORES));

	private final List<Image> layers = new ArrayList<>(8);
	private final List<int[]> offsets = new ArrayList<>(8);

	/** Adds a layer above those added before; null layers are skipped. */
	public LayerCompositor add(Image layer) {
		return add(layer, 0, 0);
	}

	public LayerCompositor add(Image layer, int dx, int dy) {
		if(layer != null) {
			layers.add(layer);
			offsets.add(new int[] { dx, dy });
		}
		return this;
	}

	/**
	 * @param fill drawn first over the whole destination, null to keep the destination's pixels under the layers
	 */
	public void composite(BufferedImage dest, Color fill, Executor executor) {
		int w = dest.getWidth();
		int h = dest.getHeight();
		int bands = bandCount(MAX_BANDS, (long) w * h, h);
		if(bands <= 1) {
			compositeBand(dest, fill, 0, h);
			return;
		}
		var tasks = new CompletableFuture<?>[bands - 1];
		for(int b = 1; b < bands; b++) {
			int y0 = h * b / bands, y1 = h * (b + 1) / bands;
			tasks[b - 1] = CompletableFuture.runAsync(() -> compositeBand(dest, fill, y0, y1), executor);
		}
		Throwable error = null;
		try {
			compositeBand(dest, fill, 0, h / bands);
		} catch(RuntimeException | Error e) {
			error = e;
		}
		// Always wait for every band, the caller reuses the images as soon as this returns.
		for(var task : tasks) {
			try {
				task.join();
			} catch(CompletionException e) {
				if(error == null)
					error = e.getCause();
			}
		}
		if(error instanceof RuntimeException re)
			throw re;
		if(error instanceof Error err)
			throw err;
		if(error != null)
			throw new CompletionException(error);
	}

	static int bandCount(int maxBands, long pixels, int height) {
		long byPixels = pixels / MIN_PIXELS_PER_BAND;
		return (int) Math.max(1, Math.min(Math.min(maxBands, byPixels), height));
	}

	private void compositeBand(BufferedImage dest, Color fill, int y0, int y1) {
		Graphics2D g = dest.createGraphics();
		try {
			g.clipRect(0, y0, dest.getWidth(), y1 - y0);
			if(fill != null) {
				g.setComposite(AlphaComposite.Src); // replace, so a transparent fill clears the previous frame
				g.setColor(fill);
				g.fillRect(0, y0, dest.getWidth(), y1 - y0);
				g.setComposite(AlphaComposite.SrcOver);
			}
			for(int i = 0; i < layers.size(); i++) {
				int[] d = offsets.get(i);
				g.drawImage(layers.get(i), d[0], d[1], null);
			}
		} finally {
			g.dispose();
		}
	}
}
