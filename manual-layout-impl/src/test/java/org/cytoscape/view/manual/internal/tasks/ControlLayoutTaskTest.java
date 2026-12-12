package org.cytoscape.view.manual.internal.tasks;

import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_HEIGHT;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_WIDTH;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_X_LOCATION;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_Y_LOCATION;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

import org.cytoscape.application.CyApplicationManager;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.view.manual.internal.tasks.ControlLayoutTask.Kind;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.model.CyNetworkViewManager;
import org.cytoscape.view.model.View;
import org.cytoscape.view.model.VisualProperty;
import org.cytoscape.work.TaskMonitor;
import org.cytoscape.work.json.JSONResult;
import org.junit.Before;
import org.junit.Test;

/*
 * #%L
 * Cytoscape Manual Layout Impl (manual-layout-impl)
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
 * CYTOSCAPE-13105: the layout align, distribute and stack commands.
 */
public class ControlLayoutTaskTest {

	private CyServiceRegistrar registrar;
	private CyNetwork network;
	private CyNetworkView view;
	private final List<CyNode> nodes = new ArrayList<>();
	private final List<View<CyNode>> nodeViews = new ArrayList<>();

	@Before
	public void setUp() {
		network = mock(CyNetwork.class);
		view = mock(CyNetworkView.class);
		when(view.getModel()).thenReturn(network);

		var viewManager = mock(CyNetworkViewManager.class);
		when(viewManager.getNetworkViews(network)).thenReturn(Set.of(view));
		registrar = mock(CyServiceRegistrar.class);
		when(registrar.getService(CyNetworkViewManager.class)).thenReturn(viewManager);
		when(registrar.getService(CyApplicationManager.class)).thenReturn(mock(CyApplicationManager.class));

		// x, y, width, height
		addNode(0, 0, 20, 10);
		addNode(100, 100, 40, 20);
		addNode(30, 50, 10, 30);
	}

	@SuppressWarnings("unchecked")
	private void addNode(double x, double y, double w, double h) {
		var node = mock(CyNode.class);
		when(node.getSUID()).thenReturn(101L + nodes.size());

		var values = new HashMap<VisualProperty<?>, Object>();
		values.put(NODE_X_LOCATION, x);
		values.put(NODE_Y_LOCATION, y);
		values.put(NODE_WIDTH, w);
		values.put(NODE_HEIGHT, h);

		View<CyNode> nv = mock(View.class);
		when(nv.getModel()).thenReturn(node);
		when(nv.getVisualProperty(any())).thenAnswer(inv -> values.get(inv.getArgument(0)));
		doAnswer(inv -> values.put(inv.getArgument(0), inv.getArgument(1))).when(nv).setVisualProperty(any(), any());
		when(view.getNodeView(node)).thenReturn(nv);

		nodes.add(node);
		nodeViews.add(nv);
	}

	private ControlLayoutTask run(Kind kind, String type) {
		var task = new ControlLayoutTask(kind, registrar);
		task.network = network;
		task.getnodeList().setValue(nodes);
		task.type.setSelectedValue(type);
		task.run(mock(TaskMonitor.class));
		return task;
	}

	private double x(int i) {
		return nodeViews.get(i).getVisualProperty(NODE_X_LOCATION);
	}

	private double y(int i) {
		return nodeViews.get(i).getVisualProperty(NODE_Y_LOCATION);
	}

	@Test
	public void testAlignLeftEdges() {
		run(Kind.ALIGN, "left");

		// Left edges are -10, 80 and 25, so each one moves to -10
		assertEquals(0, x(0), 1e-9);
		assertEquals(10, x(1), 1e-9);
		assertEquals(-5, x(2), 1e-9);
		assertEquals("y is unchanged", 100, y(1), 1e-9);
	}

	@Test
	public void testAlignVerticalCenters() {
		run(Kind.ALIGN, "vcenter");

		for (int i = 0; i < 3; i++)
			assertEquals(50, y(i), 1e-9);
	}

	@Test
	public void testDistributeHorizontalCenters() {
		run(Kind.DISTRIBUTE, "hcenter");

		// Sorted by x: 0, 30, 100; the middle one moves halfway
		assertEquals(0, x(0), 1e-9);
		assertEquals(50, x(2), 1e-9);
		assertEquals(100, x(1), 1e-9);
	}

	@Test
	public void testStackVerticalCenters() {
		run(Kind.STACK, "vertical-center");

		// Sorted by y: node 0 (h 10), node 2 (h 30), node 1 (h 20), one under the other in node 0's column
		assertEquals(0, y(0), 1e-9);
		assertEquals(20, y(2), 1e-9);
		assertEquals(45, y(1), 1e-9);
		assertEquals(0, x(2), 1e-9);
		assertEquals(0, x(1), 1e-9);
	}

	@Test
	public void testResults() {
		var task = run(Kind.ALIGN, "top");

		assertEquals("{\"nodes\":[101,102,103]}", task.getResults(JSONResult.class).getJSON());
		assertEquals("Aligned 3 nodes", task.getResults(String.class));
		assertEquals(nodes, task.getResults(List.class));
	}

	@Test
	public void testEveryChoiceHasAnAction() {
		for (var kind : Kind.values()) {
			assertEquals(6, kind.getChoices().size());

			for (var choice : kind.getChoices())
				assertNotNull(kind + " " + choice, kind.createAction(choice, null, null));
		}
	}
}
