package org.cytoscape.layout.elk.internal;

/*
 * #%L
 * Cytoscape ELK Layout Impl (layout-elk-impl)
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

import static org.cytoscape.view.presentation.property.BasicVisualLexicon.EDGE_BEND;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_HEIGHT;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_WIDTH;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_X_LOCATION;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_Y_LOCATION;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.cytoscape.model.CyEdge;
import org.cytoscape.model.CyNode;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.view.layout.AbstractLayoutTask;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.model.View;
import org.cytoscape.view.model.VisualProperty;
import org.cytoscape.view.presentation.RenderingEngineManager;
import org.cytoscape.view.presentation.property.values.BendFactory;
import org.cytoscape.view.presentation.property.values.HandleFactory;
import org.cytoscape.work.TaskMonitor;
import org.cytoscape.work.undo.UndoSupport;
import org.eclipse.elk.alg.layered.options.CrossingMinimizationStrategy;
import org.eclipse.elk.alg.layered.options.CycleBreakingStrategy;
import org.eclipse.elk.alg.layered.options.LayeredOptions;
import org.eclipse.elk.alg.layered.options.LayeringStrategy;
import org.eclipse.elk.alg.layered.options.NodePlacementStrategy;
import org.eclipse.elk.core.RecursiveGraphLayoutEngine;
import org.eclipse.elk.core.math.ElkPadding;
import org.eclipse.elk.core.options.CoreOptions;
import org.eclipse.elk.core.options.Direction;
import org.eclipse.elk.core.options.EdgeRouting;
import org.eclipse.elk.core.util.BasicProgressMonitor;
import org.eclipse.elk.graph.ElkEdge;
import org.eclipse.elk.graph.ElkNode;
import org.eclipse.elk.graph.util.ElkGraphUtil;

/**
 * Hierarchical (Sugiyama-style) layout computed by ELK Layered.
 * <p>
 * The nodes to lay out and the edges among them are copied into an ELK graph, ELK computes
 * node positions and edge routes, and the result is written back: node centres, and edge bends
 * for every edge both of whose ends were laid out. Edges that leave the laid-out set keep their
 * bends.
 */
public class ElkLayeredLayoutTask extends AbstractLayoutTask {

	private final ElkLayeredLayoutContext context;
	private final CyServiceRegistrar serviceRegistrar;

	public ElkLayeredLayoutTask(
			String displayName,
			CyNetworkView networkView,
			Set<View<CyNode>> nodesToLayOut,
			ElkLayeredLayoutContext context,
			String attrName,
			UndoSupport undo,
			CyServiceRegistrar serviceRegistrar
	) {
		super(displayName, networkView, nodesToLayOut, attrName, undo);
		this.context = context;
		this.serviceRegistrar = serviceRegistrar;
	}

	@Override
	protected void doLayout(TaskMonitor tm) {
		if (nodesToLayOut.size() < 2)
			return;

		tm.setProgress(0.0);
		tm.setStatusMessage("Building layout graph...");

		ElkNode root = ElkGraphUtil.createGraph();
		configure(root);

		Map<CyNode, ElkNode> elkNodes = new HashMap<>(nodesToLayOut.size() * 2);
		Map<ElkNode, View<CyNode>> nodeViews = new HashMap<>(nodesToLayOut.size() * 2);

		for (View<CyNode> nv : nodesToLayOut) {
			ElkNode n = ElkGraphUtil.createNode(root);
			n.setDimensions(size(nv.getVisualProperty(NODE_WIDTH)), size(nv.getVisualProperty(NODE_HEIGHT)));
			elkNodes.put(nv.getModel(), n);
			nodeViews.put(n, nv);
		}

		List<ElkEdge> elkEdges = new ArrayList<>();
		List<View<CyEdge>> edgeViews = new ArrayList<>();

		for (View<CyEdge> ev : networkView.getEdgeViewsIterable()) {
			if (cancelled)
				return;

			CyEdge e = ev.getModel();
			ElkNode source = elkNodes.get(e.getSource());
			ElkNode target = elkNodes.get(e.getTarget());

			if (source == null || target == null)
				continue; // edge leaves the set being laid out

			elkEdges.add(ElkGraphUtil.createSimpleEdge(source, target));
			edgeViews.add(ev);
		}

		tm.setProgress(0.1);
		tm.setStatusMessage("Computing hierarchical layout (" + nodesToLayOut.size() + " nodes, "
				+ elkEdges.size() + " edges)...");

		var monitor = new BasicProgressMonitor() {
			@Override
			public boolean isCanceled() {
				return cancelled;
			}
		};

		ElkSupport.call(() -> {
			new RecursiveGraphLayoutEngine().layout(root, monitor);
			return null;
		});

		if (cancelled)
			return;

		tm.setProgress(0.8);
		tm.setStatusMessage("Applying node positions...");

		// ELK gives top-left corners; Cytoscape positions nodes by their centre
		for (var entry : nodeViews.entrySet()) {
			ElkNode n = entry.getKey();
			View<CyNode> nv = entry.getValue();
			nv.setVisualProperty(NODE_X_LOCATION, n.getX() + n.getWidth() / 2.0);
			nv.setVisualProperty(NODE_Y_LOCATION, n.getY() + n.getHeight() / 2.0);
		}

		tm.setProgress(0.9);
		tm.setStatusMessage("Applying edge routes...");

		// Handles are stored relative to the end nodes, so bends must be made after the nodes move.
		applyBends(elkEdges, edgeViews);

		tm.setProgress(1.0);
	}

	private void configure(ElkNode root) {
		root.setProperty(CoreOptions.ALGORITHM, LayeredOptions.ALGORITHM_ID);
		root.setProperty(LayeredOptions.DIRECTION, switch (context.direction) {
			case DOWN -> Direction.DOWN;
			case UP -> Direction.UP;
			case RIGHT -> Direction.RIGHT;
			case LEFT -> Direction.LEFT;
		});
		root.setProperty(LayeredOptions.EDGE_ROUTING, switch (context.edgeRouting) {
			case ORTHOGONAL -> EdgeRouting.ORTHOGONAL;
			case SPLINES -> EdgeRouting.SPLINES;
			case POLYLINE, STRAIGHT -> EdgeRouting.POLYLINE;
		});
		root.setProperty(LayeredOptions.LAYERING_STRATEGY, switch (context.layering) {
			case NETWORK_SIMPLEX -> LayeringStrategy.NETWORK_SIMPLEX;
			case LONGEST_PATH -> LayeringStrategy.LONGEST_PATH;
			case COFFMAN_GRAHAM -> LayeringStrategy.COFFMAN_GRAHAM;
			case MIN_WIDTH -> LayeringStrategy.MIN_WIDTH;
		});
		root.setProperty(LayeredOptions.NODE_PLACEMENT_STRATEGY, switch (context.nodePlacement) {
			case BRANDES_KOEPF -> NodePlacementStrategy.BRANDES_KOEPF;
			case NETWORK_SIMPLEX -> NodePlacementStrategy.NETWORK_SIMPLEX;
			case LINEAR_SEGMENTS -> NodePlacementStrategy.LINEAR_SEGMENTS;
			case SIMPLE -> NodePlacementStrategy.SIMPLE;
		});
		root.setProperty(LayeredOptions.CYCLE_BREAKING_STRATEGY, CycleBreakingStrategy.GREEDY);
		root.setProperty(LayeredOptions.CROSSING_MINIMIZATION_STRATEGY, CrossingMinimizationStrategy.LAYER_SWEEP);
		root.setProperty(LayeredOptions.THOROUGHNESS, context.thoroughness);
		root.setProperty(LayeredOptions.RANDOM_SEED, context.randomSeed);
		root.setProperty(LayeredOptions.MERGE_EDGES, context.mergeEdges);

		root.setProperty(LayeredOptions.SPACING_NODE_NODE, context.nodeSpacing);
		root.setProperty(LayeredOptions.SPACING_NODE_NODE_BETWEEN_LAYERS, context.layerSpacing);
		root.setProperty(LayeredOptions.SPACING_EDGE_NODE, context.edgeNodeSpacing);
		root.setProperty(LayeredOptions.SPACING_EDGE_NODE_BETWEEN_LAYERS, context.edgeNodeSpacing);
		root.setProperty(LayeredOptions.SPACING_EDGE_EDGE, context.edgeNodeSpacing / 2.0);
		root.setProperty(LayeredOptions.SPACING_EDGE_EDGE_BETWEEN_LAYERS, context.edgeNodeSpacing / 2.0);

		root.setProperty(LayeredOptions.SEPARATE_CONNECTED_COMPONENTS, context.separateComponents);
		root.setProperty(LayeredOptions.SPACING_COMPONENT_COMPONENT, context.componentSpacing);
		root.setProperty(LayeredOptions.ASPECT_RATIO, context.aspectRatio);
		root.setProperty(LayeredOptions.PADDING, new ElkPadding(0.0));
	}

	private void applyBends(List<ElkEdge> elkEdges, List<View<CyEdge>> edgeViews) {
		var bendFactory = serviceRegistrar.getService(BendFactory.class);
		var handleFactory = serviceRegistrar.getService(HandleFactory.class);
		boolean straight = context.edgeRouting == ElkLayeredLayoutContext.EdgeRoutingStyle.STRAIGHT;
		boolean orthogonal = context.edgeRouting == ElkLayeredLayoutContext.EdgeRoutingStyle.ORTHOGONAL;
		boolean splines = context.edgeRouting == ElkLayeredLayoutContext.EdgeRoutingStyle.SPLINES;
		VisualProperty<Boolean> curved = orthogonal || splines ? edgeCurvedProperty() : null;

		for (int i = 0; i < elkEdges.size(); i++) {
			if (cancelled)
				return;

			ElkEdge edge = elkEdges.get(i);
			View<CyEdge> ev = edgeViews.get(i);
			var bend = bendFactory.createBend();

			// Self-loops keep Cytoscape's own loop drawing; ELK's loop routes look odd as handles.
			boolean selfLoop = ev.getModel().getSource() == ev.getModel().getTarget();

			if (!straight && !selfLoop && !edge.getSections().isEmpty()) {
				var sections = edge.getSections();
				int index = 0;

				// Cytoscape draws an edge from the node centre to its first handle. For orthogonal
				// routes, also pin the points where ELK leaves and enters the node borders, so
				// that the first and last segments stay axis-parallel.
				if (orthogonal) {
					var first = sections.get(0);
					bend.insertHandleAt(index++, handleFactory.createHandle(networkView, ev, first.getStartX(), first.getStartY()));
				}

				for (var section : sections) {
					for (var bp : section.getBendPoints())
						bend.insertHandleAt(index++, handleFactory.createHandle(networkView, ev, bp.getX(), bp.getY()));
				}

				if (orthogonal) {
					var last = sections.get(sections.size() - 1);
					bend.insertHandleAt(index++, handleFactory.createHandle(networkView, ev, last.getEndX(), last.getEndY()));
				}
			}

			ev.setVisualProperty(EDGE_BEND, bend);

			// Curved drawing smooths orthogonal routes into arcs, and straight drawing turns
			// spline routes into polylines. Polyline and straight routes look right either way.
			if (curved != null)
				ev.setVisualProperty(curved, splines);
		}
	}

	/**
	 * The renderer's "Curved" edge property. It belongs to the Ding renderer's lexicon rather than
	 * the API's BasicVisualLexicon, so it is looked up by name; null if no renderer provides it.
	 */
	@SuppressWarnings("unchecked")
	private VisualProperty<Boolean> edgeCurvedProperty() {
		var manager = serviceRegistrar.getService(RenderingEngineManager.class);
		var lexicon = manager == null ? null : manager.getDefaultVisualLexicon();
		var vp = lexicon == null ? null : lexicon.lookup(CyEdge.class, "edgeCurved");
		return vp != null && Boolean.class.equals(vp.getRange().getType()) ? (VisualProperty<Boolean>) vp : null;
	}

	private static double size(Double value) {
		return value == null || value.isNaN() || value < 1.0 ? 1.0 : value;
	}
}
