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

import java.util.Properties;

import org.cytoscape.model.CyNetwork;
import org.cytoscape.property.CyProperty;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.model.VisualLexicon;
import org.cytoscape.view.model.VisualProperty;
import org.cytoscape.view.presentation.RenderingEngineManager;

/**
 * Predicts whether the Ding renderer will draw edge bends for the whole
 * network. Ding only honors edge anchors (bends) at full detail, i.e. when
 * fewer than {@code render.edgeArrowThreshold} edges and fewer than
 * {@code render.coarseDetailThreshold} nodes+edges are visible, unless
 * View &gt; Show Graphics Details is on (visual property
 * {@code NETWORK_FORCE_HIGH_DETAIL}). See DingGraphLOD.
 */
final class BendVisibility {

	/** Defaults from DingGraphLOD / cytoscape3.props. */
	static final int EDGE_ARROW_THRESHOLD_DEFAULT = 1200;
	static final int COARSE_DETAIL_THRESHOLD_DEFAULT = 8000;
	static final String FORCE_HIGH_DETAIL_ID = "NETWORK_FORCE_HIGH_DETAIL";

	private BendVisibility() {
	}

	/** True if bends are not drawn when the whole network is visible at normal detail. */
	static boolean bendsHiddenAtFullView(int nodes, int edges, int edgeArrowThreshold, int coarseDetailThreshold) {
		return edges >= edgeArrowThreshold || nodes + edges >= coarseDetailThreshold;
	}

	/**
	 * Returns a warning for the user if the bends just written will not be
	 * drawn when the whole network is in view, or null if they will be.
	 */
	static String warning(CyNetworkView view, int bundledEdges, CyServiceRegistrar registrar) {
		if (isForceHighDetail(view, registrar))
			return null;
		final CyNetwork net = view.getModel();
		final int nodes = net.getNodeCount(), edges = net.getEdgeCount();
		int edgeArrow = EDGE_ARROW_THRESHOLD_DEFAULT, coarse = COARSE_DETAIL_THRESHOLD_DEFAULT;
		try {
			@SuppressWarnings("unchecked")
			final CyProperty<Properties> cyProp = registrar.getService(CyProperty.class,
					"(cyPropertyName=cytoscape3.props)");
			final Properties props = cyProp.getProperties();
			edgeArrow = parse(props.getProperty("render.edgeArrowThreshold"), edgeArrow);
			coarse = parse(props.getProperty("render.coarseDetailThreshold"), coarse);
		} catch (RuntimeException ex) {
			// use the defaults
		}
		if (!bendsHiddenAtFullView(nodes, edges, edgeArrow, coarse))
			return null;
		return message(bundledEdges, nodes, edges, edgeArrow, coarse);
	}

	static String message(int bundledEdges, int nodes, int edges, int edgeArrow, int coarse) {
		return String.format("Bundled %d edges, but Cytoscape draws edge bends only when fewer than %d edges "
				+ "and fewer than %d nodes+edges are visible (this network has %d edges and %d nodes). "
				+ "Turn on View > Show Graphics Details, or zoom in, to see the bundles.",
				bundledEdges, edgeArrow, coarse, edges, nodes);
	}

	private static boolean isForceHighDetail(CyNetworkView view, CyServiceRegistrar registrar) {
		try {
			final VisualLexicon lexicon = registrar.getService(RenderingEngineManager.class)
					.getDefaultVisualLexicon();
			final VisualProperty<?> vp = lexicon.lookup(CyNetwork.class, FORCE_HIGH_DETAIL_ID);
			return vp != null && Boolean.TRUE.equals(view.getVisualProperty(vp));
		} catch (RuntimeException ex) {
			return false;
		}
	}

	private static int parse(String s, int def) {
		if (s == null)
			return def;
		try {
			return Integer.parseInt(s.trim());
		} catch (NumberFormatException ex) {
			return def;
		}
	}
}
