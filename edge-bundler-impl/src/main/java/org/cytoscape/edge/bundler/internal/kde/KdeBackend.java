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
 * One implementation (CPU or OpenCL) of a KDE bundling iteration:
 * splat samples into a density grid, blur with a Gaussian kernel, move interior
 * samples up the normalized density gradient, smooth, and resample to uniform
 * arc length.
 */
public interface KdeBackend extends AutoCloseable {

	/** Human-readable name, e.g. the OpenCL device name. */
	String getName();

	/** Upload the initial samples (interleaved x,y; S per edge) and grid geometry. */
	void init(float[] pts, int numEdges, int samplesPerEdge, DensityGrid grid);

	/**
	 * Run one bundling iteration.
	 *
	 * @param radiusCells kernel radius in grid cells
	 * @param stepCells   advection distance in grid cells
	 * @param smoothing   Laplacian smoothing strength
	 * @param passes      number of smoothing passes
	 */
	void iterate(float radiusCells, float stepCells, float smoothing, int passes);

	/** Copy the current samples back into {@code pts}. */
	void read(float[] pts);

	/** Release resources (device buffers). Never throws. */
	@Override
	void close();
}
