package org.cytoscape.edge.bundler.internal.kde;


/*
 * #%L
 * Cytoscape Edge Bundler Impl (edge-bundler-impl)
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
 * Geometry of the regular density grid the edge samples are splatted onto.
 * Grid node (i,j) sits at world position (originX + i*cellSize, originY + j*cellSize);
 * a node is stored at index j*width + i.
 */
public final class DensityGrid {

	public final float originX;
	public final float originY;
	public final float cellSize;
	public final int width;
	public final int height;

	public DensityGrid(float originX, float originY, float cellSize, int width, int height) {
		if (cellSize <= 0 || width < 2 || height < 2)
			throw new IllegalArgumentException("Invalid grid: cell=" + cellSize + " " + width + "x" + height);
		this.originX = originX;
		this.originY = originY;
		this.cellSize = cellSize;
		this.width = width;
		this.height = height;
	}

	/**
	 * Build a grid covering the bounding box of {@code pts} (interleaved x,y),
	 * with {@code resolution} cells along the longer side, padded on every side
	 * by {@code padCells} cells so kernels near the border are not clipped.
	 *
	 * @return the grid, or null if the points have no spatial extent
	 */
	public static DensityGrid forPoints(float[] pts, int resolution, int padCells) {
		float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
		float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
		for (int i = 0; i + 1 < pts.length; i += 2) {
			final float x = pts[i], y = pts[i + 1];
			if (!Float.isFinite(x) || !Float.isFinite(y))
				continue;
			minX = Math.min(minX, x);
			maxX = Math.max(maxX, x);
			minY = Math.min(minY, y);
			maxY = Math.max(maxY, y);
		}
		final float extent = Math.max(maxX - minX, maxY - minY);
		if (!(extent > 0) || !Float.isFinite(extent))
			return null;
		final float cell = extent / resolution;
		final int w = (int) Math.ceil((maxX - minX) / cell) + 1 + 2 * padCells;
		final int h = (int) Math.ceil((maxY - minY) / cell) + 1 + 2 * padCells;
		return new DensityGrid(minX - padCells * cell, minY - padCells * cell, cell, w, h);
	}

	public int size() {
		return width * height;
	}

	/** World x to fractional grid coordinate. */
	public float u(float x) {
		return (x - originX) / cellSize;
	}

	/** World y to fractional grid coordinate. */
	public float v(float y) {
		return (y - originY) / cellSize;
	}

	/**
	 * Normalized, truncated Gaussian weights for a kernel of the given radius
	 * (in cells): 2*ceil(radius)+1 taps, sigma = radius/2.
	 */
	public static float[] gaussianWeights(float radius) {
		final int R = Math.max(1, (int) Math.ceil(radius));
		final double sigma = Math.max(0.5, radius / 2.0);
		final float[] w = new float[2 * R + 1];
		double sum = 0;
		for (int d = -R; d <= R; d++) {
			final double g = Math.exp(-(d * d) / (2 * sigma * sigma));
			w[d + R] = (float) g;
			sum += g;
		}
		for (int i = 0; i < w.length; i++)
			w[i] /= sum;
		return w;
	}

	/** Bilinear sample of a field defined on the grid nodes; 0 outside the grid. */
	public float sample(float[] field, float u, float v) {
		final int i0 = (int) Math.floor(u), j0 = (int) Math.floor(v);
		if (i0 < 0 || j0 < 0 || i0 >= width - 1 || j0 >= height - 1)
			return 0f;
		final float fx = u - i0, fy = v - j0;
		final int idx = j0 * width + i0;
		return (1 - fx) * (1 - fy) * field[idx] + fx * (1 - fy) * field[idx + 1]
				+ (1 - fx) * fy * field[idx + width] + fx * fy * field[idx + width + 1];
	}
}
