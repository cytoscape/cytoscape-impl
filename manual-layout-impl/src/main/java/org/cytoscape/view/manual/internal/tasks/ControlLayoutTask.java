package org.cytoscape.view.manual.internal.tasks;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.swing.Icon;

import org.cytoscape.application.CyApplicationManager;
import org.cytoscape.command.StringToModel;
import org.cytoscape.command.util.NodeList;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.view.layout.LayoutEdit;
import org.cytoscape.view.manual.internal.control.actions.AbstractControlAction;
import org.cytoscape.view.manual.internal.control.actions.align.HAlignCenter;
import org.cytoscape.view.manual.internal.control.actions.align.HAlignLeft;
import org.cytoscape.view.manual.internal.control.actions.align.HAlignRight;
import org.cytoscape.view.manual.internal.control.actions.align.VAlignBottom;
import org.cytoscape.view.manual.internal.control.actions.align.VAlignCenter;
import org.cytoscape.view.manual.internal.control.actions.align.VAlignTop;
import org.cytoscape.view.manual.internal.control.actions.dist.HDistCenter;
import org.cytoscape.view.manual.internal.control.actions.dist.HDistLeft;
import org.cytoscape.view.manual.internal.control.actions.dist.HDistRight;
import org.cytoscape.view.manual.internal.control.actions.dist.VDistBottom;
import org.cytoscape.view.manual.internal.control.actions.dist.VDistCenter;
import org.cytoscape.view.manual.internal.control.actions.dist.VDistTop;
import org.cytoscape.view.manual.internal.control.actions.stack.HStackBottom;
import org.cytoscape.view.manual.internal.control.actions.stack.HStackCenter;
import org.cytoscape.view.manual.internal.control.actions.stack.HStackTop;
import org.cytoscape.view.manual.internal.control.actions.stack.VStackCenter;
import org.cytoscape.view.manual.internal.control.actions.stack.VStackLeft;
import org.cytoscape.view.manual.internal.control.actions.stack.VStackRight;
import org.cytoscape.view.manual.internal.util.Util;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.model.CyNetworkViewManager;
import org.cytoscape.view.model.View;
import org.cytoscape.work.AbstractTask;
import org.cytoscape.work.ObservableTask;
import org.cytoscape.work.TaskMonitor;
import org.cytoscape.work.Tunable;
import org.cytoscape.work.json.JSONResult;
import org.cytoscape.work.undo.UndoSupport;
import org.cytoscape.work.util.ListSingleSelection;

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
 * The layout align, distribute and stack commands: the Layout Tools panel's buttons, for scripts
 * (CYTOSCAPE-13105). Each runs the button's action on the given nodes, or else the selected ones.
 */
public class ControlLayoutTask extends AbstractTask implements ObservableTask {

	/** Creates a button's action. */
	@FunctionalInterface
	interface ActionFactory {
		AbstractControlAction create(Icon icon, CyApplicationManager appMgr, UndoSupport undo);
	}

	/** A command: its name, the button behind each of its choices, in order, and the name of its undo edit. */
	public enum Kind {
		ALIGN("align", "Align", "Aligned", new Object[] {
				"left", (ActionFactory) HAlignLeft::new, "hcenter", (ActionFactory) HAlignCenter::new,
				"right", (ActionFactory) HAlignRight::new, "top", (ActionFactory) VAlignTop::new,
				"vcenter", (ActionFactory) VAlignCenter::new, "bottom", (ActionFactory) VAlignBottom::new }),
		DISTRIBUTE("distribute", "Distribute", "Distributed", new Object[] {
				"left", (ActionFactory) HDistLeft::new, "hcenter", (ActionFactory) HDistCenter::new,
				"right", (ActionFactory) HDistRight::new, "top", (ActionFactory) VDistTop::new,
				"vcenter", (ActionFactory) VDistCenter::new, "bottom", (ActionFactory) VDistBottom::new }),
		STACK("stack", "Stack", "Stacked", new Object[] {
				"vertical-left", (ActionFactory) VStackLeft::new, "vertical-center", (ActionFactory) VStackCenter::new,
				"vertical-right", (ActionFactory) VStackRight::new, "horizontal-top", (ActionFactory) HStackTop::new,
				"horizontal-center", (ActionFactory) HStackCenter::new,
				"horizontal-bottom", (ActionFactory) HStackBottom::new });

		public final String command;
		private final String editName;
		private final String verb;
		private final Map<String, ActionFactory> actions = new LinkedHashMap<>();

		Kind(String command, String editName, String verb, Object[] choices) {
			this.command = command;
			this.editName = editName;
			this.verb = verb;

			for (int i = 0; i < choices.length; i += 2)
				actions.put((String) choices[i], (ActionFactory) choices[i + 1]);
		}

		public List<String> getChoices() {
			return new ArrayList<>(actions.keySet());
		}

		/** The button's action for a choice. */
		AbstractControlAction createAction(String choice, CyApplicationManager appMgr, UndoSupport undo) {
			var factory = actions.get(choice);

			if (factory == null)
				throw new IllegalArgumentException("Unknown " + command + " type: " + choice);

			return factory.create(null, appMgr, undo);
		}
	}

	@Tunable(description = "Network", context = "nogui", gravity = 1.0,
			longDescription = StringToModel.CY_NETWORK_LONG_DESCRIPTION,
			exampleStringValue = StringToModel.CY_NETWORK_EXAMPLE_STRING)
	public CyNetwork network;

	public NodeList nodeList = new NodeList(null);

	@Tunable(description = "Nodes to move", context = "nogui", gravity = 2.0,
			longDescription = StringToModel.CY_NODE_LIST_LONG_DESCRIPTION + " If not given, the selected nodes are moved.",
			exampleStringValue = StringToModel.CY_NODE_LIST_EXAMPLE_STRING)
	public NodeList getnodeList() {
		if (network == null)
			network = serviceRegistrar.getService(CyApplicationManager.class).getCurrentNetwork();
		nodeList.setNetwork(network);
		return nodeList;
	}

	public void setnodeList(NodeList setValue) {
	}

	@Tunable(description = "Type", context = "nogui", gravity = 3.0,
			longDescription = "How to move the nodes. For align and distribute: left, hcenter or right moves them along "
					+ "the x axis by their left edges, centers or right edges; top, vcenter or bottom moves them along "
					+ "the y axis by their top edges, centers or bottom edges. For stack: vertical-left, "
					+ "vertical-center or vertical-right puts them in a column lined up by their left edges, centers "
					+ "or right edges; horizontal-top, horizontal-center or horizontal-bottom puts them in a row lined "
					+ "up by their top edges, centers or bottom edges.",
			exampleStringValue = "left")
	public ListSingleSelection<String> type;

	private final Kind kind;
	private final CyServiceRegistrar serviceRegistrar;
	private final List<CyNode> moved = new ArrayList<>();

	public ControlLayoutTask(Kind kind, CyServiceRegistrar serviceRegistrar) {
		this.kind = kind;
		this.serviceRegistrar = serviceRegistrar;
		this.type = new ListSingleSelection<>(kind.getChoices());
	}

	@Override
	public void run(TaskMonitor tm) {
		tm.setTitle("Layout " + kind.command);

		var appMgr = serviceRegistrar.getService(CyApplicationManager.class);

		if (network == null)
			network = appMgr.getCurrentNetwork();

		var view = getView(appMgr);

		if (view == null) {
			tm.showMessage(TaskMonitor.Level.ERROR, "Can't find a network view");
			return;
		}

		var nodeViews = new ArrayList<View<CyNode>>();
		var nodes = nodeList.getValue();

		if (nodes == null || nodes.isEmpty()) {
			nodeViews.addAll(Util.findSelectedNodes(view));
		} else {
			for (var node : nodes) {
				var nv = view.getNodeView(node);

				if (nv != null)
					nodeViews.add(nv);
			}
		}

		if (nodeViews.isEmpty()) {
			tm.showMessage(TaskMonitor.Level.WARN, "No nodes to move: give some, or select them");
			return;
		}

		var undo = serviceRegistrar.getService(UndoSupport.class);
		var action = kind.createAction(type.getSelectedValue(), appMgr, undo);

		if (undo != null)
			undo.postEdit(new LayoutEdit(kind.editName, view));

		action.apply(view, nodeViews);

		for (var nv : nodeViews)
			moved.add(nv.getModel());

		tm.showMessage(TaskMonitor.Level.INFO, kind.verb + " " + moved.size() + " nodes");
	}

	private CyNetworkView getView(CyApplicationManager appMgr) {
		if (network != null) {
			var views = serviceRegistrar.getService(CyNetworkViewManager.class).getNetworkViews(network);
			var current = appMgr.getCurrentNetworkView();

			if (current != null && views.contains(current))
				return current;
			if (!views.isEmpty())
				return views.iterator().next();
		}

		return null;
	}

	@Override
	public List<Class<?>> getResultClasses() {
		return List.of(String.class, List.class, JSONResult.class);
	}

	@Override
	@SuppressWarnings("unchecked")
	public <R> R getResults(Class<? extends R> type) {
		if (type == List.class)
			return (R) new ArrayList<>(moved);

		if (type == JSONResult.class) {
			var sb = new StringBuilder("{\"nodes\":[");

			for (int i = 0; i < moved.size(); i++)
				sb.append(i > 0 ? "," : "").append(moved.get(i).getSUID());

			var json = sb.append("]}").toString();
			return (R) (JSONResult) () -> json;
		}

		if (type == String.class)
			return (R) (kind.verb + " " + moved.size() + " nodes");

		return null;
	}
}
