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

import java.io.IOException;

import org.cytoscape.work.Tunable;
import org.cytoscape.work.TunableValidator;
import org.cytoscape.work.util.ListSingleSelection;

/**
 * Settings for the ELK Layered hierarchical layout. Each choice is a plain enum here so that
 * ELK types stay out of the Tunable API; {@link ElkLayeredLayoutTask} maps them onto ELK options.
 */
public class ElkLayeredLayoutContext implements TunableValidator {

	public enum FlowDirection {
		DOWN("Top to bottom"), RIGHT("Left to right"), UP("Bottom to top"), LEFT("Right to left");

		private final String label;
		FlowDirection(String label) { this.label = label; }
		@Override public String toString() { return label; }
	}

	public enum EdgeRoutingStyle {
		POLYLINE("Polyline"), ORTHOGONAL("Orthogonal"), SPLINES("Splines"), STRAIGHT("Straight (no bends)");

		private final String label;
		EdgeRoutingStyle(String label) { this.label = label; }
		@Override public String toString() { return label; }
	}

	public enum Layering {
		NETWORK_SIMPLEX("Network simplex (short edges)"),
		LONGEST_PATH("Longest path (fast)"),
		COFFMAN_GRAHAM("Coffman-Graham (bounded width)"),
		MIN_WIDTH("Minimum width");

		private final String label;
		Layering(String label) { this.label = label; }
		@Override public String toString() { return label; }
	}

	public enum NodePlacement {
		BRANDES_KOEPF("Brandes-Koepf (balanced, fast)"),
		NETWORK_SIMPLEX("Network simplex (straightest edges)"),
		LINEAR_SEGMENTS("Linear segments"),
		SIMPLE("Simple");

		private final String label;
		NodePlacement(String label) { this.label = label; }
		@Override public String toString() { return label; }
	}

	public FlowDirection direction = FlowDirection.DOWN;
	public EdgeRoutingStyle edgeRouting = EdgeRoutingStyle.POLYLINE;
	public Layering layering = Layering.NETWORK_SIMPLEX;
	public NodePlacement nodePlacement = NodePlacement.BRANDES_KOEPF;

	@Tunable(description = "Direction:", gravity = 1.0, context = "both",
			longDescription = "Direction in which edges flow; allowed values are ```Top to bottom```, ```Left to right```, ```Bottom to top``` and ```Right to left```",
			exampleStringValue = "Top to bottom")
	public ListSingleSelection<FlowDirection> getDirection() {
		var list = new ListSingleSelection<>(FlowDirection.values());
		list.setSelectedValue(direction);
		return list;
	}

	public void setDirection(ListSingleSelection<FlowDirection> list) {
		direction = list.getSelectedValue();
	}

	@Tunable(description = "Edge routing:", gravity = 1.1, context = "both",
			longDescription = "How edges are routed; allowed values are ```Polyline```, ```Orthogonal```, ```Splines``` and ```Straight (no bends)```",
			exampleStringValue = "Polyline")
	public ListSingleSelection<EdgeRoutingStyle> getEdgeRouting() {
		var list = new ListSingleSelection<>(EdgeRoutingStyle.values());
		list.setSelectedValue(edgeRouting);
		return list;
	}

	public void setEdgeRouting(ListSingleSelection<EdgeRoutingStyle> list) {
		edgeRouting = list.getSelectedValue();
	}

	@Tunable(description = "Node spacing within a layer:", gravity = 2.0, context = "both",
			longDescription = "Minimum gap between neighbouring nodes in the same layer", exampleStringValue = "30")
	public double nodeSpacing = 30.0;

	@Tunable(description = "Spacing between layers:", gravity = 2.1, context = "both",
			longDescription = "Minimum gap between consecutive layers", exampleStringValue = "60")
	public double layerSpacing = 60.0;

	@Tunable(description = "Edge-to-node spacing:", gravity = 2.2, context = "both",
			longDescription = "Minimum gap between edges and nodes", exampleStringValue = "15")
	public double edgeNodeSpacing = 15.0;

	@Tunable(description = "Lay out components separately:", gravity = 2.3, context = "both",
			longDescription = "Lay out each connected component on its own and pack them together; boolean values only, ```true``` or ```false```",
			exampleStringValue = "true")
	public boolean separateComponents = true;

	@Tunable(description = "Component spacing:", gravity = 2.4, context = "both", dependsOn = "separateComponents=true",
			longDescription = "Gap between connected components when they are laid out separately", exampleStringValue = "60")
	public double componentSpacing = 60.0;

	@Tunable(description = "Aspect ratio for packing components:", gravity = 2.5, context = "both", dependsOn = "separateComponents=true",
			longDescription = "Target width/height ratio used when packing connected components", exampleStringValue = "1.6")
	public double aspectRatio = 1.6;

	@Tunable(description = "Layer assignment:", gravity = 3.0, context = "both",
			longDescription = "How nodes are assigned to layers; allowed values are ```Network simplex (short edges)```, ```Longest path (fast)```, ```Coffman-Graham (bounded width)``` and ```Minimum width```",
			exampleStringValue = "Network simplex (short edges)")
	public ListSingleSelection<Layering> getLayering() {
		var list = new ListSingleSelection<>(Layering.values());
		list.setSelectedValue(layering);
		return list;
	}

	public void setLayering(ListSingleSelection<Layering> list) {
		layering = list.getSelectedValue();
	}

	@Tunable(description = "Node placement within layers:", gravity = 3.1, context = "both",
			longDescription = "How nodes are positioned within their layer; allowed values are ```Brandes-Koepf (balanced, fast)```, ```Network simplex (straightest edges)```, ```Linear segments``` and ```Simple```",
			exampleStringValue = "Brandes-Koepf (balanced, fast)")
	public ListSingleSelection<NodePlacement> getNodePlacement() {
		var list = new ListSingleSelection<>(NodePlacement.values());
		list.setSelectedValue(nodePlacement);
		return list;
	}

	public void setNodePlacement(ListSingleSelection<NodePlacement> list) {
		nodePlacement = list.getSelectedValue();
	}

	@Tunable(description = "Crossing reduction effort (1-100):", gravity = 3.2, context = "both",
			longDescription = "How hard to work at reducing edge crossings; higher is slower but tidier", exampleStringValue = "7")
	public int thoroughness = 7;

	@Tunable(description = "Merge parallel edges:", gravity = 3.3, context = "both",
			longDescription = "Route edges that share an endpoint together where possible; boolean values only, ```true``` or ```false```",
			exampleStringValue = "false")
	public boolean mergeEdges = false;

	@Tunable(description = "Random seed:", gravity = 3.4, context = "both",
			longDescription = "Seed for the randomized steps; the same seed gives the same layout", exampleStringValue = "1")
	public int randomSeed = 1;

	@Override
	public ValidationState getValidationState(Appendable errMsg) {
		try {
			if (nodeSpacing < 0 || layerSpacing < 0 || edgeNodeSpacing < 0 || componentSpacing < 0) {
				errMsg.append("Spacings must not be negative.");
				return ValidationState.INVALID;
			}
			if (aspectRatio <= 0) {
				errMsg.append("Aspect ratio must be greater than zero.");
				return ValidationState.INVALID;
			}
			if (thoroughness < 1 || thoroughness > 100) {
				errMsg.append("Crossing reduction effort must be between 1 and 100.");
				return ValidationState.INVALID;
			}
		} catch (IOException e) {
			// Appendable failed; the state itself is still meaningful
			return ValidationState.INVALID;
		}
		return ValidationState.OK;
	}
}
