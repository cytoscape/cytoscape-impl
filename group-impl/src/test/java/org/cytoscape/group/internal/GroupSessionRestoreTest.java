package org.cytoscape.group.internal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.cytoscape.group.CyGroup;
import org.cytoscape.group.CyGroupFactory;
import org.cytoscape.group.TestCyGroupFactory;
import org.cytoscape.model.CyEdge;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.model.NetworkTestSupport;
import org.junit.Before;
import org.junit.Test;

/*
 * #%L
 * Cytoscape Group Impl (group-impl)
 * $Id:$
 * $HeadURL:$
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
 * CYTOSCAPE-13148: a group restored from a session (the way the session reader recreates it: from its group
 * node alone, then adding its external edges) keeps the edges between its group node and other nodes.
 */
public class GroupSessionRestoreTest {

	private CyGroupFactory factory;
	private CyNetwork net;
	private CyNode a, b, c, d, g;
	private CyEdge ab, ag, gc, da, dg;

	@Before
	public void setUp() {
		factory = TestCyGroupFactory.getFactory();
		net = new NetworkTestSupport().getNetwork();
		a = net.addNode();  // a, b and c are the members
		b = net.addNode();
		c = net.addNode();
		d = net.addNode();  // outside the group
		g = net.addNode();  // the group node, shown in the network as with compound nodes

		ab = net.addEdge(a, b, true);  // internal
		ag = net.addEdge(a, g, true);  // member to its own group node
		gc = net.addEdge(g, c, true);  // group node to a member
		da = net.addEdge(d, a, true);  // external
		dg = net.addEdge(d, g, true);  // outside node to the group node

		// The group as it was created and saved
		factory.createGroup(net, g, Arrays.asList(a, b, c), Arrays.asList(ab, ag, gc, da, dg), false);
	}

	private CyGroup restore() {
		CyGroup group = factory.createGroup(net, g, false);
		group.addEdges(Arrays.asList(da));
		return group;
	}

	@Test
	public void testExpandKeepsGroupNodeEdges() {
		CyGroup group = restore();
		assertTrue("An expanded group showing its group node isn't collapsed", !group.isCollapsed(net));

		group.collapse(net);
		assertTrue(group.isCollapsed(net));
		assertTrue(!net.containsEdge(ag) && !net.containsNode(a));
		group.expand(net);

		for (CyEdge e: Arrays.asList(ab, ag, gc, da, dg))
			assertTrue("Lost " + e + " after collapse and expand", net.containsEdge(e));
		assertTrue(net.containsNode(g));
	}

	@Test
	public void testCollapsedGroupKeepsGroupNodeEdgesInTheRootNetwork() {
		// A session is saved from the root network, so collapsing mustn't drop these from it
		CyGroup group = restore();
		group.collapse(net);

		var root = group.getRootNetwork();
		for (CyEdge e: Arrays.asList(ag, gc))
			assertTrue("Root network lost " + e + " when the group collapsed", root.containsEdge(e));
	}

	@Test
	public void testCollapseMakesItsOwnMetaEdge() {
		CyGroupImpl group = (CyGroupImpl) restore();

		group.collapse(net);
		assertTrue(group.isCollapsed(net));
		assertTrue(!net.containsNode(a));

		// d's edge to a gets a meta-edge to the group node, separate from the edge drawn from d to it
		List<CyEdge> dToGroup = net.getConnectingEdgeList(d, g, CyEdge.Type.ANY);
		assertTrue(dToGroup.contains(dg));
		assertEquals(1, dToGroup.stream().filter(group::isMeta).count());
	}
}
