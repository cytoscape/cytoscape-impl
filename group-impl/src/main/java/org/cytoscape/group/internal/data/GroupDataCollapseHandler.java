package org.cytoscape.group.internal.data;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.cytoscape.application.CyUserLog;
import org.cytoscape.group.CyGroup;
import org.cytoscape.group.CyGroupManager;
import org.cytoscape.group.data.Aggregator;
import org.cytoscape.group.events.GroupAboutToCollapseEvent;
import org.cytoscape.group.events.GroupAboutToCollapseListener;
import org.cytoscape.group.events.GroupCollapsedEvent;
import org.cytoscape.group.events.GroupCollapsedListener;
import org.cytoscape.group.internal.CyGroupImpl;
import org.cytoscape.group.internal.data.aggregators.AbstractAggregator;
import org.cytoscape.model.CyColumn;
import org.cytoscape.model.CyEdge;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.model.CyTable;
import org.cytoscape.model.subnetwork.CyRootNetwork;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/*
 * #%L
 * Cytoscape Groups Impl (group-impl)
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
 * Aggregates column values when a group collapses: the member nodes' values
 * into the group node, and the values of the edges each meta-edge stands for
 * into that meta-edge.
 */
public class GroupDataCollapseHandler implements GroupAboutToCollapseListener, GroupCollapsedListener {

	/**
	 * Edge values aggregated just before a group collapsed, waiting to be set on
	 * its meta-edges once they are in the network. Keyed by group, then network.
	 */
	private final Map<CyGroup, Map<Long, Map<CyNode, Map<CyColumn, Object>>>> pendingEdgeValues = new HashMap<>();

	private final CyGroupManager cyGroupManager;
	private final CyGroupSettingsImpl cyGroupSettings;
	private static final Logger logger = LoggerFactory.getLogger(CyUserLog.NAME);

	public GroupDataCollapseHandler(final CyGroupManager groupManager, 
	                                final CyGroupSettingsImpl groupSettings) {
		this.cyGroupManager = groupManager;
		this.cyGroupSettings = groupSettings;
	}

	@Override
	public void handleEvent(GroupAboutToCollapseEvent e) {
		CyNetwork network = e.getNetwork();
		CyGroup group = e.getSource();
		
		if (e.collapsing()) {
			// Are we aggregating
			if (!cyGroupSettings.getEnableAttributeAggregation(group))
				return;

			// Yup -- all of our information is in the settings...
			CyTable nodeTable = network.getDefaultNodeTable();
			for (CyColumn column: nodeTable.getColumns()) {
				Class<?> type = column.getType();
				if (column.isPrimaryKey()) continue;

				// Skip over our own columns
				if (CyGroupSettingsImpl.AGGREGATION_SETTINGS.equals(column.getName()))
					continue;
				if (CyGroupSettingsImpl.AGGREGATION_OVERRIDE_SETTINGS.equals(column.getName()))
					continue;
				if (CyGroupSettingsImpl.VIEW_SETTINGS.equals(column.getName()))
					continue;
				if (CyGroupImpl.CHILDREN_ATTR.equals(column.getName()))
					continue;
				if (CyGroupImpl.DESCENDENTS_ATTR.equals(column.getName()))
					continue;

				// Don't aggregate the name or shared name columns by default
				if (CyNetwork.NAME.equals(column.getName())) {
					if (!haveOverride(group, column))
						continue;
				}

				if (CyRootNetwork.SHARED_NAME.equals(column.getName())) {
					if (!haveOverride(group, column))
						continue;
				}

				// Do we have an override for this group and column?
				Aggregator<?> agg = cyGroupSettings.getAggregator(group, column);
				if (agg == null) {
					continue;
				}

				// OK, aggregate
				agg.aggregate(nodeTable, group, column);
			}
			
			aggregateEdges(network, group);
		}
	}

	@Override
	public void handleEvent(GroupCollapsedEvent e) {
		if (!e.collapsed())
			return;
		
		Map<Long, Map<CyNode, Map<CyColumn, Object>>> byNetwork;
		
		synchronized (pendingEdgeValues) {
			byNetwork = pendingEdgeValues.get(e.getSource());
			if (byNetwork == null)
				return;
			
			byNetwork = new HashMap<>(byNetwork);
			pendingEdgeValues.get(e.getSource()).remove(e.getNetwork().getSUID());
		}
		
		var values = byNetwork.get(e.getNetwork().getSUID());
		if (values != null)
			setMetaEdgeValues(e.getNetwork(), e.getSource(), values);
	}

	/**
	 * Aggregates, for each node outside the group, the edges between it and the
	 * group's members, in either direction. These are the edges the meta-edge to
	 * that node will stand for (a group has one meta-edge per outside node). They
	 * have to be read now, before the members (and so their edges) leave the network.
	 */
	private void aggregateEdges(CyNetwork network, CyGroup group) {
		CyNode groupNode = group.getGroupNode();
		Set<CyNode> members = new HashSet<>(group.getNodeList());
		Map<CyNode, List<CyEdge>> edgesByPartner = new HashMap<>();

		for (CyNode member : members) {
			if (!network.containsNode(member))
				continue;
			
			for (CyEdge edge : network.getAdjacentEdgeList(member, CyEdge.Type.ANY)) {
				CyNode partner = edge.getSource() == member ? edge.getTarget() : edge.getSource();
				
				// Edges inside the group, and edges that are already on the group node, have no meta-edge
				if (members.contains(partner) || partner == groupNode)
					continue;
				
				var edges = edgesByPartner.computeIfAbsent(partner, k -> new ArrayList<>());
				
				if (!edges.contains(edge)) // a self-loop is listed twice
					edges.add(edge);
			}
		}

		Map<CyNode, Map<CyColumn, Object>> values = new HashMap<>();
		
		if (!edgesByPartner.isEmpty()) {
			CyTable edgeTable = network.getDefaultEdgeTable();
			
			for (CyColumn column : edgeTable.getColumns()) {
				if (!shouldAggregateEdgeColumn(group, column))
					continue;
				
				Aggregator<?> agg = cyGroupSettings.getAggregator(group, column);
				if (!(agg instanceof AbstractAggregator))
					continue; // only our own aggregators can aggregate edges
				
				for (var entry : edgesByPartner.entrySet()) {
					Object value = ((AbstractAggregator<?>) agg).aggregate(edgeTable, entry.getValue(), null, column);
					if (value != null)
						values.computeIfAbsent(entry.getKey(), k -> new HashMap<>()).put(column, value);
				}
			}
		}

		synchronized (pendingEdgeValues) {
			pendingEdgeValues.computeIfAbsent(group, k -> new HashMap<>()).put(network.getSUID(), values);
		}
	}

	private boolean shouldAggregateEdgeColumn(CyGroup group, CyColumn column) {
		if (column.isPrimaryKey())
			return false;
		
		String name = column.getName();
		
		// The selection is cleared on collapse anyway
		if (CyNetwork.SELECTED.equals(name))
			return false;
		
		// Meta-edges are named and given the interaction "meta" when they are made,
		// so only aggregate these if asked to
		if (CyNetwork.NAME.equals(name) || CyRootNetwork.SHARED_NAME.equals(name)
				|| CyEdge.INTERACTION.equals(name) || CyRootNetwork.SHARED_INTERACTION.equals(name))
			return haveOverride(group, column);
		
		return true;
	}

	private void setMetaEdgeValues(CyNetwork network, CyGroup group, Map<CyNode, Map<CyColumn, Object>> values) {
		CyNode groupNode = group.getGroupNode();
		
		if (!network.containsNode(groupNode))
			return;
		
		CyTable edgeTable = network.getDefaultEdgeTable();
		
		for (CyEdge edge : network.getAdjacentEdgeList(groupNode, CyEdge.Type.ANY)) {
			if (!(group instanceof CyGroupImpl) || !((CyGroupImpl) group).isMeta(edge))
				continue;
			
			CyNode partner = edge.getSource() == groupNode ? edge.getTarget() : edge.getSource();
			var columnValues = values.get(partner);
			
			if (columnValues == null)
				continue;
			
			var row = network.getRow(edge);
			
			for (var cv : columnValues.entrySet()) {
				// The column may have been deleted in the meantime
				if (edgeTable.getColumn(cv.getKey().getName()) == null)
					continue;
				
				try {
					row.set(cv.getKey().getName(), cv.getValue());
				} catch (RuntimeException ex) {
					logger.warn("Can't set " + cv.getKey().getName() + " on meta-edge " + edge.getSUID() + ": " + ex.getMessage());
				}
			}
		}
	}

	/**
	 * Determine if we have a non-NONE override for this group/column
	 */
	private boolean haveOverride(CyGroup group, CyColumn column) {
		if (cyGroupSettings.getOverrideAggregation(group, column) == null)
			return false;

		Aggregator<?> agg = cyGroupSettings.getOverrideAggregation(group, column);
		if (agg.toString().equals("None"))
			return false;

		return true;
	}
}
