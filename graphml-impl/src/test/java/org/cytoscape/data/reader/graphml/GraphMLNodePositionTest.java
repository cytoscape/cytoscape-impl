package org.cytoscape.data.reader.graphml;

import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_X_LOCATION;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_Y_LOCATION;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

import org.cytoscape.application.CyApplicationManager;
import org.cytoscape.application.NetworkViewRenderer;
import org.cytoscape.ding.NetworkViewTestSupport;
import org.cytoscape.group.CyGroupFactory;
import org.cytoscape.group.GroupTestSupport;
import org.cytoscape.io.internal.read.graphml.GraphMLReader;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.NetworkTestSupport;
import org.cytoscape.property.CyProperty;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.view.layout.CyLayoutAlgorithm;
import org.cytoscape.view.layout.CyLayoutAlgorithmManager;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.work.AbstractTask;
import org.cytoscape.work.TaskIterator;
import org.cytoscape.work.TaskMonitor;
import org.junit.Before;
import org.junit.Test;

/*
 * #%L
 * Cytoscape GraphML Impl (graphml-impl)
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
 * CYTOSCAPE-13170: GraphML nodes with numeric x and y attributes are placed there.
 */
public class GraphMLNodePositionTest {

	private CyApplicationManager appManager;
	private CyLayoutAlgorithmManager layouts;
	private CyServiceRegistrar registrar;
	private NetworkTestSupport netSupport;
	private Properties props;
	private boolean layoutRan;

	@Before
	public void setUp() {
		netSupport = new NetworkTestSupport();
		var viewFactory = new NetworkViewTestSupport().getNetworkViewFactory();
		var renderer = mock(NetworkViewRenderer.class);
		when(renderer.getNetworkViewFactory()).thenReturn(viewFactory);
		appManager = mock(CyApplicationManager.class);
		when(appManager.getDefaultNetworkViewRenderer()).thenReturn(renderer);

		// A layout that only notes that it ran
		var layout = mock(CyLayoutAlgorithm.class);
		when(layout.createTaskIterator(any(), any(), any(), any())).thenAnswer(inv -> new TaskIterator(new AbstractTask() {
			@Override
			public void run(TaskMonitor tm) {
				layoutRan = true;
			}
		}));
		layouts = mock(CyLayoutAlgorithmManager.class);
		when(layouts.getDefaultLayout()).thenReturn(layout);

		props = new Properties();
		@SuppressWarnings("unchecked")
		CyProperty<Properties> cyProps = mock(CyProperty.class);
		when(cyProps.getProperties()).thenReturn(props);
		var groupFactory = new GroupTestSupport().getGroupFactory();
		registrar = mock(CyServiceRegistrar.class);
		when(registrar.getService(CyGroupFactory.class)).thenReturn(groupFactory);
		when(registrar.getService(CyProperty.class, "(cyPropertyName=cytoscape3.props)")).thenReturn(cyProps);
	}

	private static String graphml(String xType, String yType, String... nodes) {
		var sb = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
				+ "<graphml xmlns=\"http://graphml.graphdrawing.org/xmlns\">\n");
		if (xType != null)
			sb.append("<key id=\"x\" for=\"node\" attr.name=\"x\" attr.type=\"").append(xType).append("\"/>\n");
		if (yType != null)
			sb.append("<key id=\"y\" for=\"node\" attr.name=\"y\" attr.type=\"").append(yType).append("\"/>\n");
		sb.append("<graph id=\"G\" edgedefault=\"undirected\">\n");
		for (var node : nodes)
			sb.append(node).append('\n');
		sb.append("<edge source=\"a\" target=\"b\"/>\n</graph>\n</graphml>\n");
		return sb.toString();
	}

	private static String node(String id, String x, String y) {
		return "<node id=\"" + id + "\">" + (x != null ? "<data key=\"x\">" + x + "</data>" : "")
				+ (y != null ? "<data key=\"y\">" + y + "</data>" : "") + "</node>";
	}

	/** Each node's name mapped to its view position. */
	private Map<String, double[]> read(String text) throws Exception {
		var reader = new GraphMLReader(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), layouts,
				appManager, netSupport.getNetworkFactory(), netSupport.getNetworkManager(),
				netSupport.getRootNetworkFactory(), registrar);
		reader.run(mock(TaskMonitor.class));
		CyNetwork net = reader.getNetworks()[0];
		CyNetworkView view = reader.buildCyNetworkView(net);

		var result = new HashMap<String, double[]>();
		for (var nv : view.getNodeViews()) {
			var name = net.getRow(nv.getModel()).get(CyNetwork.NAME, String.class);
			result.put(name, new double[] { nv.getVisualProperty(NODE_X_LOCATION), nv.getVisualProperty(NODE_Y_LOCATION) });
		}
		return result;
	}

	@Test
	public void testAllNodesPlacedWithoutLayout() throws Exception {
		var pos = read(graphml("double", "double", node("a", "10.5", "-20"), node("b", "300", "40.25")));

		assertFalse("No layout when every node has a position", layoutRan);
		assertEquals(10.5, pos.get("a")[0], 1e-9);
		assertEquals(-20, pos.get("a")[1], 1e-9);
		assertEquals(300, pos.get("b")[0], 1e-9);
		assertEquals(40.25, pos.get("b")[1], 1e-9);
	}

	@Test
	public void testFloatAndIntColumns() throws Exception {
		var pos = read(graphml("float", "int", node("a", "1.5", "2"), node("b", "3", "4")));

		assertFalse(layoutRan);
		assertEquals(1.5, pos.get("a")[0], 1e-6);
		assertEquals(4, pos.get("b")[1], 1e-9);
	}

	@Test
	public void testSomeNodesPlacedAfterLayout() throws Exception {
		var pos = read(graphml("double", "double", node("a", "50", "60"), node("b", null, "70")));

		assertTrue("Nodes without a position still need a layout", layoutRan);
		assertEquals(50, pos.get("a")[0], 1e-9);
		assertEquals(60, pos.get("a")[1], 1e-9);
		assertNotEquals(70, pos.get("b")[1], 1e-9);  // b has no x, so its y isn't used either
	}

	@Test
	public void testPropertyTurnsItOff() throws Exception {
		props.setProperty(GraphMLReader.USE_NODE_POSITIONS_PROPERTY, "false");
		var pos = read(graphml("double", "double", node("a", "50", "60"), node("b", "70", "80")));

		assertTrue(layoutRan);
		assertNotEquals(50, pos.get("a")[0], 1e-9);
	}

	@Test
	public void testNoPositionColumns() throws Exception {
		read(graphml(null, null, node("a", null, null), node("b", null, null)));

		assertTrue(layoutRan);
	}

	@Test
	public void testTextColumnsAreIgnored() throws Exception {
		var pos = read(graphml("string", "string", node("a", "50", "60"), node("b", "70", "80")));

		assertTrue(layoutRan);
		assertNotEquals(50, pos.get("a")[0], 1e-9);
	}
}
