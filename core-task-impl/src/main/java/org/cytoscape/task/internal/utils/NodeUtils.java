package org.cytoscape.task.internal.utils;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

import org.cytoscape.model.CyEdge;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;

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

public final class NodeUtils {

	private NodeUtils() {
	}

	/**
	 * Returns the nodes that are neighbors of at least two of the given nodes, in any edge direction.
	 * The given nodes themselves are never returned.
	 */
	public static Set<CyNode> getSharedNeighbors(CyNetwork network, Collection<CyNode> nodes) {
		var nodeSet = new HashSet<>(nodes);
		var seen = new HashSet<CyNode>();
		var shared = new LinkedHashSet<CyNode>();

		for (var node : nodeSet) {
			// Use a set, so parallel edges to the same neighbor count only once
			for (var neighbor : new LinkedHashSet<>(network.getNeighborList(node, CyEdge.Type.ANY))) {
				if (!nodeSet.contains(neighbor) && !seen.add(neighbor))
					shared.add(neighbor);
			}
		}

		return shared;
	}
}
