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
 * Pure (host-side) operations on the sampled edge polylines used by the KDE
 * edge bundler. Points are stored interleaved (x0,y0,x1,y1,...), S samples per
 * edge, edge e occupying floats [2*S*e, 2*S*(e+1)). The first and last sample of
 * every edge are the (fixed) node positions. The OpenCL kernels mirror these
 * operations exactly, so this class is also the CPU reference implementation.
 */
public final class PolylineOps {

	private PolylineOps() {
	}

	/** Straight-line initial sampling of every edge with S uniformly spaced points. */
	public static float[] straight(double[] srcX, double[] srcY, double[] tgtX, double[] tgtY, int S) {
		if (S < 2)
			throw new IllegalArgumentException("S must be >= 2");
		final int E = srcX.length;
		final float[] pts = new float[2 * S * E];
		for (int e = 0; e < E; e++) {
			final int base = 2 * S * e;
			for (int k = 0; k < S; k++) {
				final double t = (double) k / (S - 1);
				pts[base + 2 * k] = (float) (srcX[e] + t * (tgtX[e] - srcX[e]));
				pts[base + 2 * k + 1] = (float) (srcY[e] + t * (tgtY[e] - srcY[e]));
			}
		}
		return pts;
	}

	/** Length of polyline e. */
	public static double length(float[] pts, int e, int S) {
		final int base = 2 * S * e;
		double len = 0;
		for (int k = 1; k < S; k++) {
			final double dx = pts[base + 2 * k] - pts[base + 2 * k - 2];
			final double dy = pts[base + 2 * k + 1] - pts[base + 2 * k - 1];
			len += Math.sqrt(dx * dx + dy * dy);
		}
		return len;
	}

	/**
	 * One Laplacian smoothing pass: p_k' = (1-a) p_k + a (p_{k-1}+p_{k+1})/2 for
	 * interior samples; endpoints copied unchanged.
	 */
	public static void smooth(float[] in, float[] out, int numEdges, int S, float alpha) {
		for (int e = 0; e < numEdges; e++)
			smoothEdge(in, out, e, S, alpha);
	}

	/** Smoothing pass for a single edge (see {@link #smooth}). */
	public static void smoothEdge(float[] in, float[] out, int e, int S, float alpha) {
		final int base = 2 * S * e;
		out[base] = in[base];
		out[base + 1] = in[base + 1];
		out[base + 2 * S - 2] = in[base + 2 * S - 2];
		out[base + 2 * S - 1] = in[base + 2 * S - 1];
		for (int k = 1; k < S - 1; k++) {
			final int i = base + 2 * k;
			out[i] = (1 - alpha) * in[i] + alpha * 0.5f * (in[i - 2] + in[i + 2]);
			out[i + 1] = (1 - alpha) * in[i + 1] + alpha * 0.5f * (in[i - 1] + in[i + 3]);
		}
	}

	/**
	 * Resample polyline e of {@code in} (S points) to {@code n} points uniformly
	 * spaced in arc length, written to {@code out} at {@code outOffset}
	 * (interleaved). Includes both endpoints. Uses a two-pointer walk, no
	 * temporary arrays (same as the OpenCL kernel).
	 */
	public static void resample(float[] in, int e, int S, float[] out, int outOffset, int n) {
		final int base = 2 * S * e;
		final double total = length(in, e, S);
		if (total <= 0 || n < 2) {
			for (int j = 0; j < n; j++) {
				out[outOffset + 2 * j] = in[base];
				out[outOffset + 2 * j + 1] = in[base + 1];
			}
			return;
		}
		int seg = 0; // current segment [seg, seg+1]
		double segStart = 0; // arc length at sample seg
		double segLen = segLen(in, base, 0);
		for (int j = 0; j < n; j++) {
			final double target = total * j / (n - 1);
			while (seg < S - 2 && segStart + segLen < target) {
				segStart += segLen;
				seg++;
				segLen = segLen(in, base, seg);
			}
			final double t = segLen > 0 ? Math.min(1.0, Math.max(0.0, (target - segStart) / segLen)) : 0;
			final int i = base + 2 * seg;
			out[outOffset + 2 * j] = (float) (in[i] + t * (in[i + 2] - in[i]));
			out[outOffset + 2 * j + 1] = (float) (in[i + 1] + t * (in[i + 3] - in[i + 1]));
		}
		// Pin endpoints exactly
		out[outOffset] = in[base];
		out[outOffset + 1] = in[base + 1];
		out[outOffset + 2 * n - 2] = in[base + 2 * S - 2];
		out[outOffset + 2 * n - 1] = in[base + 2 * S - 1];
	}

	private static double segLen(float[] p, int base, int k) {
		final double dx = p[base + 2 * k + 2] - p[base + 2 * k];
		final double dy = p[base + 2 * k + 3] - p[base + 2 * k + 1];
		return Math.sqrt(dx * dx + dy * dy);
	}

	/** Resample every edge to S uniformly spaced points (in -> out). */
	public static void resampleAll(float[] in, float[] out, int numEdges, int S) {
		for (int e = 0; e < numEdges; e++)
			resample(in, e, S, out, 2 * S * e, S);
	}

	/** Blend toward the straight line: p = (1-r) p + r * straight. */
	public static void relax(float[] pts, int numEdges, int S, float r) {
		if (r <= 0)
			return;
		for (int e = 0; e < numEdges; e++) {
			final int base = 2 * S * e;
			final float sx = pts[base], sy = pts[base + 1];
			final float tx = pts[base + 2 * S - 2], ty = pts[base + 2 * S - 1];
			for (int k = 1; k < S - 1; k++) {
				final float t = (float) k / (S - 1);
				final int i = base + 2 * k;
				pts[i] = (1 - r) * pts[i] + r * (sx + t * (tx - sx));
				pts[i + 1] = (1 - r) * pts[i + 1] + r * (sy + t * (ty - sy));
			}
		}
	}

	/**
	 * Convert polyline e to {@code numHandles} interior bend handle positions,
	 * uniformly spaced in arc length (excluding the endpoints). Returns
	 * interleaved x,y.
	 */
	public static float[] toHandles(float[] pts, int e, int S, int numHandles) {
		final float[] tmp = new float[2 * (numHandles + 2)];
		resample(pts, e, S, tmp, 0, numHandles + 2);
		final float[] h = new float[2 * numHandles];
		System.arraycopy(tmp, 2, h, 0, 2 * numHandles);
		return h;
	}
}
