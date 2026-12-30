package org.cytoscape.task.internal.select;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;

import org.cytoscape.application.CyApplicationManager;
import org.cytoscape.event.CyEventHelper;
import org.cytoscape.model.CyEdge;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.model.CyTableUtil;
import org.cytoscape.model.NetworkTestSupport;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.view.model.CyNetworkViewManager;
import org.cytoscape.work.Task;
import org.cytoscape.work.TaskMonitor;
import org.cytoscape.work.undo.UndoSupport;
import org.junit.Before;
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

/**
 * Uses the example network of the NDEx query types, to check that each query can be reproduced (CYTOSCAPE-12514).
 */
public class SelectSharedNeighborsTaskTest {

	private final TaskMonitor tm = mock(TaskMonitor.class);
	private final UndoSupport undoSupport = mock(UndoSupport.class);
	private final CyServiceRegistrar serviceRegistrar = mock(CyServiceRegistrar.class);
	private CyNetwork net;

	@Before
	public void setUp() {
		var appManager = mock(CyApplicationManager.class);
		when(serviceRegistrar.getService(CyApplicationManager.class)).thenReturn(appManager);
		when(serviceRegistrar.getService(CyEventHelper.class)).thenReturn(mock(CyEventHelper.class));
		when(serviceRegistrar.getService(CyNetworkViewManager.class)).thenReturn(mock(CyNetworkViewManager.class));
		when(serviceRegistrar.getService(UndoSupport.class)).thenReturn(undoSupport);

		net = new NetworkTestSupport().getNetwork();
		when(appManager.getCurrentNetwork()).thenReturn(net);

		for (var name : "A B C D E F".split(" "))
			net.getRow(net.addNode()).set(CyNetwork.NAME, name);
		for (var name : "AB AC AF BC BE BF CD CF".split(" "))
			net.getRow(net.addEdge(node(name.substring(0, 1)), node(name.substring(1)), false)).set(CyNetwork.NAME, name);
	}

	@Test
	public void addsSharedNeighbors() throws Exception {
		select("A", "B");
		run(new SelectSharedNeighborsTask(net, serviceRegistrar));

		assertSelected("A B C F", "");
		verify(undoSupport).postEdit(any(SelectionEdit.class));
	}

	@Test
	public void interconnect() throws Exception {
		select("A", "B");
		run(new SelectSharedNeighborsTask(net, serviceRegistrar),
				new SelectEdgesBetweenSelectedNodesTask(net, serviceRegistrar));

		assertSelected("A B C F", "AB AC AF BC BF CF");
	}

	@Test
	public void interconnectCommand() throws Exception {
		select("A", "B");
		var task = new SelectTask(serviceRegistrar);
		task.sharedNeighbors = true;
		task.edgesBetweenSelectedNodes = true;
		run(task);

		assertSelected("A B C F", "AB AC AF BC BF CF");
	}

	@Test
	public void commandIgnoresAddedFirstNeighbors() throws Exception {
		// D and E have no shared neighbors, but their first neighbors (B and C) share A and F
		select("D", "E");
		var task = new SelectTask(serviceRegistrar);
		task.sharedNeighbors = true;
		task.firstNeighbors.setSelectedValue("any");
		run(task);

		assertSelected("B C D E", "");
	}

	@Test
	public void neighborhood() throws Exception {
		select("B");
		run(new SelectFirstNeighborsTask(net, CyEdge.Type.ANY, serviceRegistrar),
				new SelectEdgesBetweenSelectedNodesTask(net, serviceRegistrar));

		assertSelected("A B C E F", "AB AC AF BC BE BF CF");
	}

	@Test
	public void adjacent() throws Exception {
		select("B");
		run(new SelectAdjacentEdgesTask(net, serviceRegistrar), new SelectConnectedNodesTask(net, serviceRegistrar));

		assertSelected("A B C E F", "AB BC BE BF");
	}

	@Test
	public void direct() throws Exception {
		select("A", "B");
		run(new SelectEdgesBetweenSelectedNodesTask(net, serviceRegistrar));

		assertSelected("A B", "AB");
	}

	private CyNode node(String name) {
		return net.getNodeList().stream()
				.filter(n -> name.equals(net.getRow(n).get(CyNetwork.NAME, String.class)))
				.findFirst().get();
	}

	private void select(String... names) {
		for (var name : names)
			net.getRow(node(name)).set(CyNetwork.SELECTED, true);
	}

	private void run(Task... tasks) throws Exception {
		for (var task : tasks)
			task.run(tm);
	}

	private void assertSelected(String nodes, String edges) {
		var selectedNodes = new TreeSet<String>();
		for (var node : CyTableUtil.getNodesInState(net, CyNetwork.SELECTED, true))
			selectedNodes.add(net.getRow(node).get(CyNetwork.NAME, String.class));
		var selectedEdges = new TreeSet<String>();
		for (var edge : CyTableUtil.getEdgesInState(net, CyNetwork.SELECTED, true))
			selectedEdges.add(net.getRow(edge).get(CyNetwork.NAME, String.class));

		assertEquals(names(nodes), selectedNodes);
		assertEquals(names(edges), selectedEdges);
	}

	private static Set<String> names(String names) {
		return names.isEmpty() ? Set.of() : new TreeSet<>(Arrays.asList(names.split(" ")));
	}
}
