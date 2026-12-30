package org.cytoscape.task.internal.utils;

import static org.junit.Assert.assertEquals;

import java.util.List;
import java.util.Set;

import org.cytoscape.model.NetworkTestSupport;
import org.junit.Test;

/*
 * #%L
 * Cytoscape Core Task Impl (core-task-impl)
 * $Id:$
 * $HeadURL:$
 * %%
 * Copyright (C) 2026 The Cytoscape Consortium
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

public class NodeUtilsTest {

	private final NetworkTestSupport support = new NetworkTestSupport();

	@Test
	public void needsTwoDifferentNodes() {
		var net = support.getNetwork();
		var a = net.addNode();
		var b = net.addNode();
		var shared = net.addNode();
		var single = net.addNode();
		net.addEdge(a, shared, true);
		net.addEdge(shared, b, false);
		// Parallel edges, in both directions, are still only one neighbor
		net.addEdge(a, single, true);
		net.addEdge(a, single, true);
		net.addEdge(single, a, true);

		assertEquals(Set.of(shared), NodeUtils.getSharedNeighbors(net, List.of(a, b)));
		assertEquals(Set.of(), NodeUtils.getSharedNeighbors(net, List.of(a, a)));
		assertEquals(Set.of(), NodeUtils.getSharedNeighbors(net, List.of(a)));
		assertEquals(Set.of(), NodeUtils.getSharedNeighbors(net, List.of()));
	}

	@Test
	public void neverReturnsTheGivenNodes() {
		var net = support.getNetwork();
		var a = net.addNode();
		var b = net.addNode();
		var c = net.addNode();
		net.addEdge(a, b, false);
		net.addEdge(b, c, false);
		net.addEdge(c, a, false);
		net.addEdge(a, a, false);

		assertEquals(Set.of(), NodeUtils.getSharedNeighbors(net, List.of(a, b, c)));
		assertEquals(Set.of(c), NodeUtils.getSharedNeighbors(net, List.of(a, b)));
	}
}
