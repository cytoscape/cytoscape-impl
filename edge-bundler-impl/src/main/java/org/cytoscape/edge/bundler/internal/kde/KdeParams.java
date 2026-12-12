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
 * Parameters of the KDE edge bundler. Defaults work for most networks; see
 * {@link #validate()} for the accepted ranges.
 */
public final class KdeParams {

	/** Number of sample points per edge, including both endpoints. */
	public int samplesPerEdge = 32;
	/** Density grid resolution along the longer side of the network bounding box. */
	public int gridResolution = 512;
	/** Number of bundling iterations. */
	public int iterations = 12;
	/** Initial kernel bandwidth (radius) as a fraction of the network's larger extent. */
	public double bandwidth = 0.06;
	/** Factor the bandwidth is multiplied by after each iteration. */
	public double bandwidthDecay = 0.8;
	/** Distance a point moves up the density gradient per iteration, as a fraction of the bandwidth. */
	public double attraction = 0.5;
	/** Laplacian smoothing strength (0 = none, 1 = maximal) applied after each advection step. */
	public double smoothing = 0.5;
	/** Number of smoothing passes per iteration. */
	public int smoothingPasses = 2;
	/** Final blend toward straight edges: 0 = fully bundled, 1 = straight. */
	public double relaxation = 0.1;

	/** Clamp all parameters into their valid ranges. Returns this. */
	public KdeParams validate() {
		samplesPerEdge = clamp(samplesPerEdge, 4, 256);
		gridResolution = clamp(gridResolution, 64, 4096);
		iterations = clamp(iterations, 1, 200);
		bandwidth = clamp(bandwidth, 0.002, 0.5);
		bandwidthDecay = clamp(bandwidthDecay, 0.3, 1.0);
		attraction = clamp(attraction, 0.0, 2.0);
		smoothing = clamp(smoothing, 0.0, 1.0);
		smoothingPasses = clamp(smoothingPasses, 0, 20);
		relaxation = clamp(relaxation, 0.0, 1.0);
		return this;
	}

	/** Kernel radius (in grid cells) used in iteration {@code it} (0-based). */
	public float radiusCells(int it) {
		final double r0 = Math.min(bandwidth * gridResolution, gridResolution / 4.0);
		return (float) Math.max(1.0, r0 * Math.pow(bandwidthDecay, it));
	}

	static int clamp(int v, int lo, int hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	static double clamp(double v, double lo, double hi) {
		if (Double.isNaN(v))
			return lo;
		return Math.max(lo, Math.min(hi, v));
	}
}
