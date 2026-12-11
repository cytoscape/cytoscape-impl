package org.cytoscape.group.internal.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Arrays;

import org.cytoscape.group.CyGroup;
import org.cytoscape.group.TestCyGroupFactory;
import org.cytoscape.group.data.Aggregator;
import org.cytoscape.group.data.AttributeHandlingType;
import org.cytoscape.group.events.GroupAboutToCollapseEvent;
import org.cytoscape.group.events.GroupCollapsedEvent;
import org.cytoscape.group.internal.data.aggregators.DoubleAggregator;
import org.cytoscape.group.internal.data.aggregators.IntegerAggregator;
import org.cytoscape.group.internal.data.aggregators.StringAggregator;
import org.cytoscape.model.CyColumn;
import org.cytoscape.model.CyEdge;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.model.NetworkTestSupport;
import org.junit.Test;

/** CYTOSCAPE-12827: meta-edges get the aggregated values of the edges they stand for. */
public class MetaEdgeAggregationTest {

	private CyGroupSettingsImpl settings(boolean enabled) {
		var settings = mock(CyGroupSettingsImpl.class);
		when(settings.getEnableAttributeAggregation(any(CyGroup.class))).thenReturn(enabled);
		when(settings.getAggregator(any(CyGroup.class), any(CyColumn.class))).thenAnswer(inv -> {
			CyColumn column = inv.getArgument(1);
			Aggregator<?> agg = null;
			if (column.getType() == Double.class)
				agg = new DoubleAggregator(AttributeHandlingType.AVG);
			else if (column.getType() == Integer.class)
				agg = new IntegerAggregator(AttributeHandlingType.SUM);
			else if (column.getType() == String.class)
				agg = new StringAggregator(AttributeHandlingType.CSV);
			return agg;
		});
		return settings;
	}

	@Test
	public void testMetaEdgesAggregateTheirEdges() {
		var net = new NetworkTestSupport().getNetwork();
		var edgeTable = net.getDefaultEdgeTable();
		edgeTable.createColumn("weight", Double.class, false);
		edgeTable.createColumn("count", Integer.class, false);
		edgeTable.createColumn("label", String.class, false);

		CyNode a = net.addNode(), b = net.addNode(), c = net.addNode(), g = net.addNode();
		net.getRow(c).set(CyNetwork.NAME, "C");
		net.getRow(g).set(CyNetwork.NAME, "G");

		CyEdge ac = net.addEdge(a, c, true);
		CyEdge bc = net.addEdge(b, c, true);
		CyEdge ca = net.addEdge(c, a, true); // the other way: the same meta-edge
		CyEdge ab = net.addEdge(a, b, true); // inside the group: not aggregated

		net.getRow(ac).set(CyNetwork.NAME, "A-C");
		set(net, ac, 1.0, 2, "x");
		set(net, bc, 3.0, 5, "y");
		set(net, ca, 10.0, 7, "z");
		set(net, ab, 100.0, 100, "inside");

		var group = TestCyGroupFactory.getFactory().createGroup(net, g, Arrays.asList(a, b),
				Arrays.asList(ac, bc, ca, ab), true);

		var handler = new GroupDataCollapseHandler(null, settings(true));
		// The test event helper doesn't deliver events, so send them around collapse()
		handler.handleEvent(new GroupAboutToCollapseEvent(group, net, true));
		group.collapse(net);
		handler.handleEvent(new GroupCollapsedEvent(group, net, true));

		// One meta-edge stands for A->C, B->C and C->A
		var metaEdges = net.getConnectingEdgeList(g, c, CyEdge.Type.ANY);
		assertEquals(1, metaEdges.size());
		var row = net.getRow(metaEdges.get(0));
		assertEquals((1.0 + 3.0 + 10.0) / 3, row.get("weight", Double.class), 1e-9);
		assertEquals(Integer.valueOf(2 + 5 + 7), row.get("count", Integer.class));
		var labels = Arrays.asList(row.get("label", String.class).split(","));
		assertEquals(3, labels.size());
		assertTrue(labels.containsAll(Arrays.asList("x", "y", "z")));

		// Names aren't aggregated unless asked to
		assertFalse(String.valueOf(row.get(CyNetwork.NAME, String.class)).contains("A-C"));
	}

	@Test
	public void testNothingWhenAggregationIsOff() {
		var net = new NetworkTestSupport().getNetwork();
		net.getDefaultEdgeTable().createColumn("weight", Double.class, false);
		CyNode a = net.addNode(), c = net.addNode(), g = net.addNode();
		CyEdge ac = net.addEdge(a, c, true);
		net.getRow(ac).set("weight", 4.0);

		var group = TestCyGroupFactory.getFactory().createGroup(net, g, Arrays.asList(a), Arrays.asList(ac), true);
		var handler = new GroupDataCollapseHandler(null, settings(false));
		handler.handleEvent(new GroupAboutToCollapseEvent(group, net, true));
		group.collapse(net);
		handler.handleEvent(new GroupCollapsedEvent(group, net, true));

		assertNull(net.getRow(net.getConnectingEdgeList(g, c, CyEdge.Type.ANY).get(0)).get("weight", Double.class));
	}

	private static void set(CyNetwork net, CyEdge e, double weight, int count, String label) {
		var row = net.getRow(e);
		row.set("weight", weight);
		row.set("count", count);
		row.set("label", label);
	}
}
