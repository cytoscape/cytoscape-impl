package org.cytoscape.task.internal.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.cytoscape.model.CyEdge;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.model.NetworkTestSupport;
import org.junit.Test;

public class EdgeUtilsTest {

	private final NetworkTestSupport support = new NetworkTestSupport();

	/** The old way: every pair of nodes. */
	private static Set<CyEdge> pairwise(CyNetwork net, List<CyNode> nodes) {
		var edges = new HashSet<CyEdge>();
		for (var n1 : nodes)
			for (var n2 : nodes)
				edges.addAll(net.getConnectingEdgeList(n1, n2, CyEdge.Type.ANY));
		return edges;
	}

	@Test
	public void matchesPairwiseLookup() {
		var net = support.getNetwork();
		var random = new Random(3);
		var nodes = new ArrayList<CyNode>();
		for (int i = 0; i < 200; i++)
			nodes.add(net.addNode());
		for (int i = 0; i < 600; i++)
			net.addEdge(nodes.get(random.nextInt(200)), nodes.get(random.nextInt(200)), random.nextBoolean());
		// self-loops and parallel edges
		net.addEdge(nodes.get(0), nodes.get(0), true);
		net.addEdge(nodes.get(1), nodes.get(2), true);
		net.addEdge(nodes.get(2), nodes.get(1), false);

		var subset = new ArrayList<>(nodes.subList(0, 90));
		var expected = pairwise(net, subset);

		assertEquals(expected, new HashSet<>(EdgeUtils.getEdgesBetween(net, subset)));
		assertEquals(expected, new HashSet<>(EdgeUtils.getEdgesBetween(net, new HashSet<>(subset))));
	}

	@Test
	public void ignoresNodesNotInTheNetwork() {
		var net = support.getNetwork();
		var a = net.addNode();
		var b = net.addNode();
		var e = net.addEdge(a, b, true);
		var other = support.getNetwork().addNode();

		assertEquals(Set.of(e), EdgeUtils.getEdgesBetween(net, List.of(a, b, other)));
		assertTrue(EdgeUtils.getEdgesBetween(net, List.of(a)).isEmpty());
	}
}
