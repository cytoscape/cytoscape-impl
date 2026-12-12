package org.cytoscape.edge.bundler.internal.kde;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PolylineOpsTest {

	private static final float EPS = 1e-4f;

	@Test
	public void straightSamplesAreUniformAndIncludeEndpoints() {
		float[] p = PolylineOps.straight(new double[] { 0, 10 }, new double[] { 0, 0 },
				new double[] { 4, 10 }, new double[] { 0, 8 }, 5);
		assertEquals(20, p.length);
		assertArrayEquals(new float[] { 0, 0, 1, 0, 2, 0, 3, 0, 4, 0 }, slice(p, 0, 10), EPS);
		assertArrayEquals(new float[] { 10, 0, 10, 2, 10, 4, 10, 6, 10, 8 }, slice(p, 10, 20), EPS);
		assertEquals(4.0, PolylineOps.length(p, 0, 5), EPS);
		assertEquals(8.0, PolylineOps.length(p, 1, 5), EPS);
	}

	@Test
	public void resampleProducesUniformArcLength() {
		// L-shaped polyline: (0,0) -> (3,0) -> (3,1), length 4, with uneven samples
		float[] in = { 0, 0, 2.5f, 0, 3, 0, 3, 1 };
		float[] out = new float[10];
		PolylineOps.resample(in, 0, 4, out, 0, 5);
		assertArrayEquals(new float[] { 0, 0, 1, 0, 2, 0, 3, 0, 3, 1 }, out, EPS);
	}

	@Test
	public void resampleOfDegenerateEdgeCollapsesToPoint() {
		float[] in = { 2, 3, 2, 3, 2, 3 };
		float[] out = new float[6];
		PolylineOps.resample(in, 0, 3, out, 0, 3);
		assertArrayEquals(in, out, 0f);
	}

	@Test
	public void smoothKeepsEndpointsAndStraightensKinks() {
		float[] in = { 0, 0, 1, 2, 2, 0 };
		float[] out = new float[6];
		PolylineOps.smooth(in, out, 1, 3, 1f);
		assertArrayEquals(new float[] { 0, 0, 1, 0, 2, 0 }, out, EPS);
		PolylineOps.smooth(in, out, 1, 3, 0f);
		assertArrayEquals(in, out, EPS);
		PolylineOps.smooth(in, out, 1, 3, 0.5f);
		assertArrayEquals(new float[] { 0, 0, 1, 1, 2, 0 }, out, EPS);
	}

	@Test
	public void relaxBlendsTowardStraightLine() {
		float[] p = { 0, 0, 1, 4, 2, 0 };
		PolylineOps.relax(p, 1, 3, 0.25f);
		assertArrayEquals(new float[] { 0, 0, 1, 3, 2, 0 }, p, EPS);
		PolylineOps.relax(p, 1, 3, 1f);
		assertArrayEquals(new float[] { 0, 0, 1, 0, 2, 0 }, p, EPS);
	}

	@Test
	public void toHandlesReturnsInteriorPointsOnly() {
		float[] p = PolylineOps.straight(new double[] { 0 }, new double[] { 0 }, new double[] { 10 },
				new double[] { 0 }, 11);
		float[] h = PolylineOps.toHandles(p, 0, 11, 4);
		assertArrayEquals(new float[] { 2, 0, 4, 0, 6, 0, 8, 0 }, h, EPS);
	}

	private static float[] slice(float[] a, int from, int to) {
		return java.util.Arrays.copyOfRange(a, from, to);
	}
}
