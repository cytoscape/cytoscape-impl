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

import java.util.stream.IntStream;

/**
 * Multi-threaded CPU implementation of a KDE bundling iteration. It performs
 * the same steps as the OpenCL kernels in {@code KdeBundlerKernels.cl} and is
 * used when no OpenCL device is available (or the device fails).
 */
public final class JavaKdeBackend implements KdeBackend {

	private float[] pts;
	private float[] tmpPts;
	private int numEdges;
	private int S;
	private DensityGrid grid;
	private float[] density;
	private float[] blurTmp;
	private final boolean parallel;

	public JavaKdeBackend() {
		this(true);
	}

	public JavaKdeBackend(boolean parallel) {
		this.parallel = parallel;
	}

	@Override
	public String getName() {
		return "Java (" + (parallel ? Runtime.getRuntime().availableProcessors() + " threads" : "1 thread") + ")";
	}

	@Override
	public void init(float[] pts, int numEdges, int samplesPerEdge, DensityGrid grid) {
		this.pts = pts.clone();
		this.tmpPts = new float[pts.length];
		this.numEdges = numEdges;
		this.S = samplesPerEdge;
		this.grid = grid;
		this.density = new float[grid.size()];
		this.blurTmp = new float[grid.size()];
	}

	private IntStream range(int n) {
		final IntStream s = IntStream.range(0, n);
		return parallel ? s.parallel() : s;
	}

	@Override
	public void iterate(float radiusCells, float stepCells, float smoothing, int passes) {
		splat(pts, numEdges, S, grid, density);
		final float[] w = DensityGrid.gaussianWeights(radiusCells);
		blur(w);
		advect(stepCells);
		for (int p = 0; p < passes; p++) {
			final float[] src = pts, dst = tmpPts;
			range(numEdges).forEach(e -> PolylineOps.smoothEdge(src, dst, e, S, smoothing));
			swap();
		}
		final float[] src = pts, dst = tmpPts;
		range(numEdges).forEach(e -> PolylineOps.resample(src, e, S, dst, 2 * S * e, S));
		swap();
	}

	private void swap() {
		final float[] t = pts;
		pts = tmpPts;
		tmpPts = t;
	}

	/**
	 * Bilinear splat of every sample, weighted by the polyline length it
	 * represents (half of each adjacent segment, in cells), so the density is a
	 * discretized line integral of the edges.
	 */
	static void splat(float[] pts, int numEdges, int S, DensityGrid g, float[] density) {
		java.util.Arrays.fill(density, 0f);
		final int W = g.width, H = g.height;
		final float inv = 1f / g.cellSize;
		for (int e = 0; e < numEdges; e++) {
			final int base = 2 * S * e;
			for (int k = 0; k < S; k++) {
				final int i = base + 2 * k;
				final float x = pts[i], y = pts[i + 1];
				float w = 0f;
				if (k > 0)
					w += (float) Math.hypot(x - pts[i - 2], y - pts[i - 1]);
				if (k < S - 1)
					w += (float) Math.hypot(pts[i + 2] - x, pts[i + 3] - y);
				w *= 0.5f * inv;
				final float u = (x - g.originX) * inv, v = (y - g.originY) * inv;
				final int i0 = (int) Math.floor(u), j0 = (int) Math.floor(v);
				if (i0 < 0 || j0 < 0 || i0 >= W - 1 || j0 >= H - 1)
					continue;
				final float fx = u - i0, fy = v - j0;
				final int idx = j0 * W + i0;
				density[idx] += w * (1 - fx) * (1 - fy);
				density[idx + 1] += w * fx * (1 - fy);
				density[idx + W] += w * (1 - fx) * fy;
				density[idx + W + 1] += w * fx * fy;
			}
		}
	}

	/** Separable Gaussian blur of {@link #density} in place (via blurTmp). */
	private void blur(float[] w) {
		final int W = grid.width, H = grid.height, R = (w.length - 1) / 2;
		final float[] in = density, tmp = blurTmp;
		range(H).forEach(y -> {
			final int row = y * W;
			for (int x = 0; x < W; x++) {
				float s = 0f;
				final int lo = Math.max(-R, -x), hi = Math.min(R, W - 1 - x);
				for (int d = lo; d <= hi; d++)
					s += w[d + R] * in[row + x + d];
				tmp[row + x] = s;
			}
		});
		range(W).forEach(x -> {
			for (int y = 0; y < H; y++) {
				float s = 0f;
				final int lo = Math.max(-R, -y), hi = Math.min(R, H - 1 - y);
				for (int d = lo; d <= hi; d++)
					s += w[d + R] * tmp[(y + d) * W + x];
				in[y * W + x] = s;
			}
		});
	}

	/** Move interior samples by stepCells along the normalized density gradient. */
	private void advect(float stepCells) {
		final float[] p = pts, dens = density;
		final DensityGrid g = grid;
		final float step = stepCells * g.cellSize;
		range(numEdges).forEach(e -> {
			final int base = 2 * S * e;
			for (int k = 1; k < S - 1; k++) {
				final int i = base + 2 * k;
				final float u = g.u(p[i]), v = g.v(p[i + 1]);
				final float gx = g.sample(dens, u + 1, v) - g.sample(dens, u - 1, v);
				final float gy = g.sample(dens, u, v + 1) - g.sample(dens, u, v - 1);
				final float len = (float) Math.sqrt(gx * gx + gy * gy);
				if (len > 1e-12f) {
					p[i] += step * gx / len;
					p[i + 1] += step * gy / len;
				}
			}
		});
	}

	@Override
	public void read(float[] out) {
		System.arraycopy(pts, 0, out, 0, pts.length);
	}

	@Override
	public void close() {
		pts = tmpPts = density = blurTmp = null;
	}
}
