package org.cytoscape.edge.bundler.internal;


/*
 * #%L
 * Cytoscape Edge Bundler Impl (edge-bundler-impl)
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

import static org.cytoscape.view.presentation.property.BasicVisualLexicon.EDGE_SELECTED;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_SELECTED;

import java.util.ArrayList;
import java.util.List;

import org.cytoscape.model.CyEdge;
import org.cytoscape.model.CyNode;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.model.View;

/** Chooses the edges to bundle. Self-loops and edges without node views are skipped. */
final class EdgeSelection {

	static final int ALL = 0;
	static final int SELECTED_NODES = 1;
	static final int SELECTED_EDGES = 2;

	private EdgeSelection() {
	}

	static List<View<CyEdge>> select(CyNetworkView view, int selection) {
		final List<View<CyEdge>> result = new ArrayList<>();
		for (View<CyEdge> ev : view.getEdgeViews()) {
			final CyEdge edge = ev.getModel();
			if (edge.getSource() == edge.getTarget())
				continue;
			final View<CyNode> s = view.getNodeView(edge.getSource());
			final View<CyNode> t = view.getNodeView(edge.getTarget());
			if (s == null || t == null)
				continue;
			if (selection == SELECTED_NODES
					&& !(Boolean.TRUE.equals(s.getVisualProperty(NODE_SELECTED))
							&& Boolean.TRUE.equals(t.getVisualProperty(NODE_SELECTED))))
				continue;
			if (selection == SELECTED_EDGES && !Boolean.TRUE.equals(ev.getVisualProperty(EDGE_SELECTED)))
				continue;
			result.add(ev);
		}
		return result;
	}
}
