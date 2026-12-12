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

import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;

/**
 * Kernel density estimation edge bundling (KDEEB): Hurter, Ersoy &amp; Telea,
 * "Graph Bundling by Kernel Density Estimation", EuroVis 2012, in the GPU
 * formulation of van der Zwan, Codreanu &amp; Telea, "CUBu: Universal
 * Real-Time Bundling for Large Graphs", IEEE TVCG 2016.
 * <p>
 * Each edge is sampled into S points. Every iteration estimates the edge
 * density on a grid, moves each sample a fixed distance up the density
 * gradient, smooths and resamples the polylines, and then shrinks the kernel.
 * The cost per iteration is linear in the number of samples plus the grid
 * size; unlike force-directed bundling there is no pairwise edge compatibility
 * computation, so it scales to very large networks and maps directly onto a
 * GPU.
 */
public final class KdeBundler {

	private KdeBundler() {
	}

	/**
	 * Bundle edges in place.
	 *
	 * @param pts      samples, interleaved x,y, S per edge (see {@link PolylineOps#straight})
	 * @param numEdges number of edges
	 * @param p        parameters (validated)
	 * @param backend  the backend to run on
	 * @param progress receives values in [0,1]; may be null
	 * @param cancel   returns true to stop early; may be null
	 * @return the number of iterations performed, or -1 if the input has no spatial extent
	 */
	public static int bundle(float[] pts, int numEdges, KdeParams p, KdeBackend backend,
			DoubleConsumer progress, BooleanSupplier cancel) {
		p.validate();
		final int S = p.samplesPerEdge;
		if (pts.length != 2 * S * numEdges)
			throw new IllegalArgumentException("pts length " + pts.length + " != 2*S*E");
		final int pad = (int) Math.ceil(p.radiusCells(0)) + 2;
		final DensityGrid grid = DensityGrid.forPoints(pts, p.gridResolution, pad);
		if (grid == null)
			return -1;

		backend.init(pts, numEdges, S, grid);
		int it = 0;
		for (; it < p.iterations; it++) {
			if (cancel != null && cancel.getAsBoolean())
				break;
			final float r = p.radiusCells(it);
			backend.iterate(r, (float) (p.attraction * r), (float) p.smoothing, p.smoothingPasses);
			if (progress != null)
				progress.accept((it + 1) / (double) p.iterations);
		}
		backend.read(pts);
		PolylineOps.relax(pts, numEdges, S, (float) p.relaxation);
		return it;
	}
}
