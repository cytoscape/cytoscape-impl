package org.cytoscape.task.internal.utils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

import org.cytoscape.model.CyEdge;
import org.cytoscape.model.CyIdentifiable;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.model.CyTable;
import org.cytoscape.model.subnetwork.CySubNetwork;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.presentation.property.BasicVisualLexicon;

/*
 * #%L
 * Cytoscape Core Task Impl (core-task-impl)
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

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

import org.cytoscape.model.CyEdge;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;

public final class EdgeUtils {

	private EdgeUtils() {
	}

	/**
	 * Returns the edges of the network whose source and target are both in the given nodes,
	 * self-loops included. This visits each node's adjacent edges once, instead of calling
	 * {@link CyNetwork#getConnectingEdgeList} for every pair of nodes, which is O(n²).
	 */
	public static Set<CyEdge> getEdgesBetween(CyNetwork network, Collection<CyNode> nodes) {
		var nodeSet = nodes instanceof Set ? (Set<CyNode>) nodes : new HashSet<>(nodes);
		var edges = new LinkedHashSet<CyEdge>();

		for (var node : nodeSet) {
			for (var edge : network.getAdjacentEdgeList(node, CyEdge.Type.ANY)) {
				var other = edge.getSource() == node ? edge.getTarget() : edge.getSource();

				if (nodeSet.contains(other))
					edges.add(edge);
			}
		}

		return edges;
	}
}
