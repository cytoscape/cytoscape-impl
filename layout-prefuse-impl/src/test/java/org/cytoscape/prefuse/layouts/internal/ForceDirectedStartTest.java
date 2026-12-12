package org.cytoscape.prefuse.layouts.internal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;

import org.junit.Test;

import prefuse.util.force.DragForce;
import prefuse.util.force.ForceItem;
import prefuse.util.force.ForceSimulator;
import prefuse.util.force.NBodyForce;
import prefuse.util.force.SpringForce;
import prefuse.util.force.StateMonitor;

public class ForceDirectedStartTest {

	private static List<ForceItem> items(int n) {
		var list = new ArrayList<ForceItem>();
		for (int i = 0; i < n; i++)
			list.add(new ForceItem());
		return list;
	}

	@Test
	public void spreadGivesDistinctPositionsInADisc() {
		var items = items(5000);
		ForceDirectedLayoutTask.spreadItems(items, 50f);

		var seen = new HashSet<Long>();
		double radius = 50 * Math.sqrt(items.size());

		for (var item : items) {
			float x = item.location[0], y = item.location[1];
			assertTrue(Math.hypot(x, y) <= radius + 1e-3);
			seen.add(((long) Float.floatToIntBits(x) << 32) | (Float.floatToIntBits(y) & 0xffffffffL));
		}

		assertEquals(items.size(), seen.size());
	}

	@Test
	public void spreadIsRepeatable() {
		var a = items(100);
		var b = items(100);
		ForceDirectedLayoutTask.spreadItems(a, 50f);
		ForceDirectedLayoutTask.spreadItems(b, 50f);

		for (int i = 0; i < a.size(); i++) {
			assertEquals(a.get(i).location[0], b.get(i).location[0], 0f);
			assertEquals(a.get(i).location[1], b.get(i).location[1], 0f);
		}
	}

	@Test
	public void zeroSpringLengthStillSpreads() {
		var items = items(10);
		ForceDirectedLayoutTask.spreadItems(items, 0f);
		assertFalse(items.get(0).location[0] == items.get(1).location[0] && items.get(0).location[1] == items.get(1).location[1]);
	}

	/** 5,000 nodes from the spread start; from (0,0) this took about 12 s, or overflowed the stack. */
	@Test(timeout = 20000)
	public void largeLayoutFinishesQuickly() {
		int n = 5000;
		var monitor = new StateMonitor();
		var sim = new ForceSimulator(monitor, false);
		sim.addForce(new NBodyForce(monitor));
		sim.addForce(new SpringForce());
		sim.addForce(new DragForce());

		var items = items(n);
		items.forEach(sim::addItem);
		var random = new Random(1);
		for (int i = 0; i < 3 * n; i++)
			sim.addSpring(items.get(random.nextInt(n)), items.get(random.nextInt(n)), 1e-4f, 50f);

		ForceDirectedLayoutTask.spreadItems(items, 50f);

		long timestep = 1000L;
		for (int i = 0; i < 100; i++) {
			timestep *= (1.0 - i / 100.0);
			sim.runSimulator(timestep + 50);
		}

		for (var item : items)
			assertTrue(Float.isFinite(item.location[0]) && Float.isFinite(item.location[1]));
	}
}
