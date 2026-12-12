package org.cytoscape.edge.bundler.internal;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BendVisibilityTest {

	@Test
	public void smallNetworkShowsBends() {
		// galFiltered: 331 nodes, 362 edges
		assertFalse(BendVisibility.bendsHiddenAtFullView(331, 362, 1200, 8000));
	}

	@Test
	public void tooManyEdgesHidesBends() {
		assertTrue(BendVisibility.bendsHiddenAtFullView(500, 1200, 1200, 8000));
		// ivacaftor coauthor network
		assertTrue(BendVisibility.bendsHiddenAtFullView(6368, 10387, 1200, 8000));
	}

	@Test
	public void tooManyElementsHidesBends() {
		assertTrue(BendVisibility.bendsHiddenAtFullView(7500, 600, 1200, 8000));
	}

	@Test
	public void raisedThresholdsShowBends() {
		assertFalse(BendVisibility.bendsHiddenAtFullView(6368, 10387, 20000, 20000));
	}

	@Test
	public void messageNamesTheFix() {
		String m = BendVisibility.message(10387, 6368, 10387, 1200, 8000);
		assertTrue(m.contains("Show Graphics Details"));
		assertTrue(m.contains("1200"));
		assertTrue(m.contains("10387"));
	}
}
