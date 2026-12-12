package org.cytoscape.ding.impl;

import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_HEIGHT;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_WIDTH;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_X_LOCATION;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_Y_LOCATION;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.ArrayList;
import java.util.List;

import org.cytoscape.ding.NetworkViewTestSupport;
import org.cytoscape.graph.render.immed.EdgeAnchors;
import org.cytoscape.model.CyEdge;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.model.CyNetworkViewSnapshot;
import org.junit.Test;

/*
 * #%L
 * Cytoscape Ding View/Presentation Impl (ding-presentation-impl)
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

/** CYTOSCAPE-12542: parallel edges between close nodes are packed closer instead of ballooning. */
public class ParallelEdgeSpacingTest {

	private static final double EPS = 1e-3;

	@Test
	public void testStepKeepsNodeSizeWhenNodesAreFarApart() {
		assertEquals(130.0, DEdgeDetails.autoBendStep(130, 1000, 3), EPS);
		assertEquals(130.0, DEdgeDetails.autoBendStep(130, 520, 3), EPS);  // exactly at the cap
	}

	@Test
	public void testStepIsCappedByDistanceWhenNodesAreClose() {
		// The ticket's example: 130-wide nodes 260 apart; the outer edges may go out a quarter of 260
		assertEquals(65.0, DEdgeDetails.autoBendStep(130, 260, 3), EPS);
		// Seven edges: the outermost pair is three steps out, and still within a quarter of the distance
		assertEquals(0.25 * 260 / 3, DEdgeDetails.autoBendStep(130, 260, 7), EPS);
	}

	@Test
	public void testStepWithOneEdge() {
		assertEquals(130.0, DEdgeDetails.autoBendStep(130, 10, 1), EPS);
		assertEquals(130.0, DEdgeDetails.autoBendStep(130, 10, 0), EPS);
	}

	@Test
	public void testAnchorsOfThreeEdgesBetweenCloseNodes() {
		// Offsets: the first edge is straight, the others one step out on either side
		assertEquals(List.of(0.0, 65.0, 65.0), anchorOffsets(260));
	}

	@Test
	public void testAnchorsOfThreeEdgesBetweenFarNodes() {
		assertEquals(List.of(0.0, 130.0, 130.0), anchorOffsets(1000));
	}

	/** Distances of each edge's automatic anchor from the line between two 130x60 nodes the given distance apart. */
	private List<Double> anchorOffsets(double distance) {
		var support = new NetworkViewTestSupport();
		CyNetwork network = support.getNetwork();
		CyNode a = network.addNode();
		CyNode b = network.addNode();
		List<CyEdge> edges = List.of(network.addEdge(a, b, true), network.addEdge(a, b, true), network.addEdge(b, a, true));

		CyNetworkView view = support.getNetworkViewFactory().createNetworkView(network);
		for (CyNode n : List.of(a, b)) {
			var nv = view.getNodeView(n);
			nv.setVisualProperty(NODE_WIDTH, 130.0);
			nv.setVisualProperty(NODE_HEIGHT, 60.0);
			nv.setVisualProperty(NODE_Y_LOCATION, 0.0);
		}
		view.getNodeView(a).setVisualProperty(NODE_X_LOCATION, 0.0);
		view.getNodeView(b).setVisualProperty(NODE_X_LOCATION, distance);

		CyNetworkViewSnapshot snapshot = view.createSnapshot();
		var details = new DEdgeDetails(null);
		List<Double> offsets = new ArrayList<>();
		float[] anchor = new float[2];
		for (CyEdge e : edges) {
			EdgeAnchors anchors = details.getAnchors(snapshot, snapshot.getEdgeView(view.getEdgeView(e).getSUID()));
			if (anchors == null || anchors.numAnchors() == 0) {
				offsets.add(0.0);
				continue;
			}
			assertEquals(1, anchors.numAnchors());
			anchors.getAnchor(0, anchor);
			assertEquals(distance / 2, anchor[0], EPS);  // anchored at the midpoint, perpendicular to the edge
			offsets.add((double) Math.round(Math.abs(anchor[1]) * 1000) / 1000);
		}
		offsets.sort(null);
		return offsets;
	}
}
