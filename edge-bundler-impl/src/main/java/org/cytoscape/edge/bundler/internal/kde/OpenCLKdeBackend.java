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

import java.util.ArrayList;
import java.util.List;

import org.cytoscape.cycl.CyCLBuffer;
import org.cytoscape.cycl.CyCLDevice;
import org.cytoscape.cycl.CyCLKernel;
import org.cytoscape.cycl.CyCLProgram;

/**
 * OpenCL implementation of a KDE bundling iteration through CyCL. All state
 * stays on the device between iterations; only the final samples are read
 * back. Any CyCL failure surfaces as a RuntimeException, so the caller can
 * fall back to {@link JavaKdeBackend}.
 */
public final class OpenCLKdeBackend implements KdeBackend {

	static final String PROGRAM_NAME = "KdeEdgeBundler";
	static final String[] KERNELS = { "ClearGrid", "Splat", "BlurX", "BlurY", "Advect", "Smooth", "Resample" };
	/** Max kernel radius in cells (weights buffer size 2*MAX_RADIUS+1). */
	static final int MAX_RADIUS = 1024;

	private final CyCLDevice device;
	private final CyCLProgram program;
	private final List<CyCLBuffer> buffers = new ArrayList<>();

	private CyCLBuffer bufPts, bufPtsTmp, bufGrid, bufBlurTmp, bufDensity, bufWeights;
	private int numEdges, S, nPts;
	private DensityGrid grid;
	private float scale;

	public OpenCLKdeBackend(CyCLDevice device) {
		this.device = device;
		this.program = device.addProgram(PROGRAM_NAME,
				OpenCLKdeBackend.class.getResource("KdeBundlerKernels.cl"), KERNELS, null, false);
		if (program == null)
			throw new IllegalStateException("Could not build OpenCL program " + PROGRAM_NAME);
	}

	@Override
	public String getName() {
		return "OpenCL (" + device.getName().trim() + ")";
	}

	@Override
	public void init(float[] pts, int numEdges, int samplesPerEdge, DensityGrid grid) {
		this.numEdges = numEdges;
		this.S = samplesPerEdge;
		this.nPts = numEdges * samplesPerEdge;
		this.grid = grid;
		this.scale = fixedPointScale(pts, numEdges, samplesPerEdge, grid.cellSize);

		bufPts = track(device.createBuffer(pts));
		bufPtsTmp = track(device.createBuffer(new float[pts.length]));
		bufGrid = track(device.createBuffer(new int[grid.size()]));
		bufBlurTmp = track(device.createBuffer(new float[grid.size()]));
		bufDensity = track(device.createBuffer(new float[grid.size()]));
		bufWeights = track(device.createBuffer(new float[2 * MAX_RADIUS + 1]));
	}

	/**
	 * Scale for the fixed-point density accumulation: the sum of all sample
	 * weights equals the total polyline length in cells; leave 4x headroom for
	 * lengthening during bundling so no cell can overflow a signed int.
	 */
	static float fixedPointScale(float[] pts, int numEdges, int S, float cellSize) {
		double total = 0;
		for (int e = 0; e < numEdges; e++)
			total += PolylineOps.length(pts, e, S);
		total /= cellSize;
		final double s = 1.5e9 / (4.0 * total + 1.0);
		return (float) Math.max(1.0, Math.min(65536.0, s));
	}

	private CyCLBuffer track(CyCLBuffer b) {
		buffers.add(b);
		return b;
	}

	private CyCLKernel k(String name) {
		return program.getKernel(name);
	}

	private static long[] global(long n, long local) {
		return new long[] { ((n + local - 1) / local) * local };
	}

	@Override
	public void iterate(float radiusCells, float stepCells, float smoothing, int passes) {
		final long L = 64;
		final int W = grid.width, H = grid.height, G = grid.size();
		final float inv = 1f / grid.cellSize;

		float[] w = DensityGrid.gaussianWeights(Math.min(radiusCells, MAX_RADIUS));
		final int R = (w.length - 1) / 2;
		bufWeights.setFromHost(w, w.length, 0);

		k("ClearGrid").execute(global(G, L), new long[] { L }, bufGrid, G);
		k("Splat").execute(global(nPts, L), new long[] { L }, bufPts, nPts, S, bufGrid, W, H,
				grid.originX, grid.originY, inv, scale);
		k("BlurX").execute(global(G, L), new long[] { L }, bufGrid, bufBlurTmp, W, H, bufWeights, R, 1f / scale);
		k("BlurY").execute(global(G, L), new long[] { L }, bufBlurTmp, bufDensity, W, H, bufWeights, R);
		k("Advect").execute(global(nPts, L), new long[] { L }, bufPts, nPts, S, bufDensity, W, H,
				grid.originX, grid.originY, inv, stepCells * grid.cellSize);
		for (int p = 0; p < passes; p++) {
			k("Smooth").execute(global(nPts, L), new long[] { L }, bufPts, bufPtsTmp, nPts, S, smoothing);
			swap();
		}
		k("Resample").execute(global(numEdges, L), new long[] { L }, bufPts, bufPtsTmp, numEdges, S);
		swap();
	}

	private void swap() {
		final CyCLBuffer t = bufPts;
		bufPts = bufPtsTmp;
		bufPtsTmp = t;
	}

	@Override
	public void read(float[] pts) {
		bufPts.getFromDevice(pts, pts.length, 0);
	}

	@Override
	public void close() {
		for (CyCLBuffer b : buffers) {
			try {
				b.free();
			} catch (Throwable t) {
				// ignore: best effort
			}
		}
		buffers.clear();
	}
}
