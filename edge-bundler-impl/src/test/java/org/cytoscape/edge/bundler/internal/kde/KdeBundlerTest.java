package org.cytoscape.edge.bundler.internal.kde;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class KdeBundlerTest {

	@Test
	public void gridCoversPointsWithPadding() {
		float[] pts = { 0, 0, 100, 50 };
		DensityGrid g = DensityGrid.forPoints(pts, 100, 5);
		assertNotNull(g);
		assertEquals(1f, g.cellSize, 1e-6f);
		assertEquals(-5f, g.originX, 1e-6f);
		assertEquals(-5f, g.originY, 1e-6f);
		assertEquals(111, g.width);
		assertEquals(61, g.height);
		assertEquals(5f, g.u(0f), 1e-6f);
		assertNull(DensityGrid.forPoints(new float[] { 3, 3, 3, 3 }, 100, 5));
	}

	@Test
	public void gaussianWeightsAreNormalizedAndSymmetric() {
		float[] w = DensityGrid.gaussianWeights(6.3f);
		assertEquals(15, w.length);
		float sum = 0;
		for (int i = 0; i < w.length; i++) {
			sum += w[i];
			assertEquals(w[i], w[w.length - 1 - i], 1e-7f);
		}
		assertEquals(1f, sum, 1e-5f);
		assertTrue(w[7] > w[6]);
	}

	@Test
	public void bilinearSampling() {
		DensityGrid g = new DensityGrid(0, 0, 1, 3, 3);
		float[] f = { 0, 1, 2, 0, 1, 2, 0, 1, 2 };
		assertEquals(0.5f, g.sample(f, 0.5f, 0.5f), 1e-6f);
		assertEquals(1.5f, g.sample(f, 1.5f, 1f), 1e-6f);
		assertEquals(0f, g.sample(f, -1f, 1f), 0f);
	}

	@Test
	public void splatConservesTotalEdgeLength() {
		float[] pts = PolylineOps.straight(new double[] { 10 }, new double[] { 10 }, new double[] { 50 },
				new double[] { 40 }, 9);
		DensityGrid g = DensityGrid.forPoints(pts, 64, 4);
		float[] dens = new float[g.size()];
		JavaKdeBackend.splat(pts, 1, 9, g, dens);
		double sum = 0;
		for (float d : dens)
			sum += d;
		assertEquals(PolylineOps.length(pts, 0, 9) / g.cellSize, sum, 1e-3);
	}

	@Test
	public void paramsAreClamped() {
		KdeParams p = new KdeParams();
		p.samplesPerEdge = 1;
		p.bandwidth = Double.NaN;
		p.relaxation = 3;
		p.validate();
		assertEquals(4, p.samplesPerEdge);
		assertEquals(0.002, p.bandwidth, 0);
		assertEquals(1.0, p.relaxation, 0);
		assertTrue(p.radiusCells(100) >= 1f);
	}

	/** Two nearby parallel edges are pulled together; endpoints stay fixed. */
	@Test
	public void parallelEdgesAreBundled() {
		final int S = 16;
		double[] sx = { 0, 0 }, sy = { 0, 10 }, tx = { 200, 200 }, ty = { 0, 10 };
		float[] pts = PolylineOps.straight(sx, sy, tx, ty, S);
		KdeParams p = new KdeParams();
		p.samplesPerEdge = S;
		p.relaxation = 0;
		int its = KdeBundler.bundle(pts, 2, p, new JavaKdeBackend(false), null, null);
		assertEquals(p.iterations, its);

		final int mid = 2 * (S / 2);
		final float gapBefore = 10f;
		final float gapAfter = Math.abs(pts[2 * S + mid + 1] - pts[mid + 1]);
		assertTrue("midpoint gap " + gapAfter, gapAfter < gapBefore * 0.25f);
		// endpoints unchanged
		assertEquals(0f, pts[0], 0f);
		assertEquals(0f, pts[1], 0f);
		assertEquals(200f, pts[2 * S - 2], 0f);
		assertEquals(10f, pts[4 * S - 1], 0f);
	}

	/** A single isolated edge has a symmetric density, so it stays (nearly) straight. */
	@Test
	public void isolatedEdgeStaysStraight() {
		final int S = 16;
		float[] pts = PolylineOps.straight(new double[] { 0, 0 }, new double[] { 0, 1000 },
				new double[] { 100, 1000 }, new double[] { 0, 1100 }, S);
		KdeParams p = new KdeParams();
		p.samplesPerEdge = S;
		p.bandwidth = 0.01;
		p.relaxation = 0;
		KdeBundler.bundle(pts, 2, p, new JavaKdeBackend(), null, null);
		for (int k = 0; k < S; k++)
			assertEquals(0f, pts[2 * k + 1], 0.5f);
	}

	@Test
	public void cancelStopsEarly() {
		float[] pts = PolylineOps.straight(new double[] { 0, 0 }, new double[] { 0, 5 },
				new double[] { 100, 100 }, new double[] { 0, 5 }, 8);
		KdeParams p = new KdeParams();
		p.samplesPerEdge = 8;
		assertEquals(0, KdeBundler.bundle(pts, 2, p, new JavaKdeBackend(), null, () -> true));
	}

	@Test
	public void fixedPointScaleAvoidsOverflow() {
		float[] pts = PolylineOps.straight(new double[] { 0 }, new double[] { 0 }, new double[] { 1e6 },
				new double[] { 0 }, 4);
		float s = OpenCLKdeBackend.fixedPointScale(pts, 1, 4, 1f);
		assertTrue(s >= 1f);
		assertTrue(4.0 * 1e6 * s < Integer.MAX_VALUE);
	}
}
