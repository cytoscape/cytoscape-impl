package org.cytoscape.task.internal.group;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.StringJoiner;

import org.cytoscape.group.CyGroup;
import org.cytoscape.group.CyGroupManager;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.model.CyRow;
import org.cytoscape.model.CyTableUtil;
import org.cytoscape.model.subnetwork.CyRootNetwork;
import org.cytoscape.model.subnetwork.CySubNetwork;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.task.internal.utils.DataUtils;
import org.cytoscape.work.AbstractTask;
import org.cytoscape.work.TaskMonitor;

/*
 * #%L
 * Cytoscape Core Task Impl (core-task-impl)
 * $Id:$
 * $HeadURL:$
 * %%
 * Copyright (C) 2012 - 2026 The Cytoscape Consortium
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

public abstract class AbstractGroupTask extends AbstractTask {

	/**
	 * Names a group: its group node's shared name, and its name in each of the group's networks that shows
	 * the group node, which would otherwise stay empty (or keep the old name) until the group is
	 * collapsed (CYTOSCAPE-13072).
	 */
	static void nameGroup(CyGroup group, String name) {
		CyNode groupNode = group.getGroupNode();
		CyRootNetwork root = group.getRootNetwork();
		root.getRow(groupNode, CyRootNetwork.SHARED_ATTRS).set(CyRootNetwork.SHARED_NAME, name);

		for (CyNetwork network: group.getNetworkSet()) {
			if (!network.equals(root) && network.containsNode(groupNode))
				network.getRow(groupNode).set(CyNetwork.NAME, name);
		}
	}
	
	protected CyNetwork net;
	protected final CyServiceRegistrar serviceRegistrar;
	
	public AbstractGroupTask(CyServiceRegistrar serviceRegistrar) {
		this.serviceRegistrar = serviceRegistrar;
	}

	protected List<CyGroup> getGroupList(TaskMonitor tm, String groupList) {
		CyGroupManager groupMgr = serviceRegistrar.getService(CyGroupManager.class);
		Set<CyGroup> allGroups = groupMgr.getGroupSet(net);
		
		if (groupList.equalsIgnoreCase("all")) {
			return new ArrayList<>(allGroups);
		} else if (groupList.equalsIgnoreCase("selected")) {
			return getSelectedGroups();
		} else if (groupList.equalsIgnoreCase("unselected")) {
			return getUnselectedGroups();
		}
		
		String[] groups = DataUtils.getCSV(groupList);
		List<CyGroup> returnGroups = new ArrayList<>();
		
		for (String groupName: groups) {
			CyGroup group = getGroup(groupName);
			if (group != null) {
				returnGroups.add(group);
			} else {
				tm.showMessage(TaskMonitor.Level.ERROR, "Unable to find group '"+groupName+"' in network "+net);
				return null;
			}
		}
		
		return returnGroups;
	}

	protected CyGroup getGroup(String groupName) {
		CyRootNetwork rootNet = ((CySubNetwork)net).getRootNetwork();
		Set<CyGroup> allGroups = serviceRegistrar.getService(CyGroupManager.class).getGroupSet(net);
		
		for (CyGroup group: allGroups) {
			CyRow groupRow = rootNet.getRow(group.getGroupNode(), CyRootNetwork.SHARED_ATTRS);
			if (groupName.length() > 5 && groupName.substring(0, 5).equalsIgnoreCase("suid:")) {
				String suidString = groupRow.get(CyNetwork.SUID, Long.class).toString();
				if (suidString != null && groupName.substring(5).equals(suidString))
					return group;
			} else if (groupName.equals(groupRow.get(CyRootNetwork.SHARED_NAME, String.class)))
				return group;
		}
		return null;
	}

	protected List<CyGroup> getSelectedGroups() {
		List<CyNode> selectedNodes = CyTableUtil.getNodesInState(net, CyNetwork.SELECTED, true);
		return getGroupsFromNodes(selectedNodes);
	}

	protected List<CyGroup> getUnselectedGroups() {
		List<CyNode> selectedNodes = CyTableUtil.getNodesInState(net, CyNetwork.SELECTED, false);
		return getGroupsFromNodes(selectedNodes);
	}

	protected List<CyGroup> getGroupsFromNodes(List<CyNode> nodes) {
		List<CyGroup> groups = new ArrayList<>();
		CyGroupManager groupMgr = serviceRegistrar.getService(CyGroupManager.class);
		
		for (CyNode node: nodes) {
			CyGroup group = groupMgr.getGroup(node, net);
			if (group != null)
				groups.add(group);
		}

		return groups;
	}

	protected String getGroupName(CyGroup group) {
		CyRootNetwork rootNet = ((CySubNetwork)net).getRootNetwork();
		CyRow groupRow = rootNet.getRow(group.getGroupNode(), CyRootNetwork.SHARED_ATTRS);
		return groupRow.get(CyRootNetwork.SHARED_NAME, String.class);
	}

	protected String getGroupDesc(CyGroup group) {
		Long suid = group.getGroupNode().getSUID();
		int nodes = group.getNodeList().size();
		int externalEdges = group.getExternalEdgeList().size();
		int internalEdges = group.getInternalEdgeList().size();
		return "Group: "+getGroupName(group)+" (suid: "+suid+") with "+nodes+
		       " nodes, "+internalEdges+" internal edges, and "+externalEdges+" external edges";
	}

	protected Set<CyGroup>getGroups(CyNetwork net, List<CyNode>nodeList) {
		Set<CyGroup> groupList = new HashSet<>();
		CyGroupManager groupMgr = serviceRegistrar.getService(CyGroupManager.class);

		// For each node that is in a group, or is a group, add it to our list
		for (CyNode node: nodeList) {
			if (groupMgr.isGroup(node, net))
				groupList.add(groupMgr.getGroup(node, net));
			else if (groupMgr.getGroupsForNode(node, net) != null)
				groupList.addAll(groupMgr.getGroupsForNode(node, net));
		}
		
		return groupList;
	}
	
	protected String getGroupSetString(Collection<CyGroup> groups) {
		StringBuilder buffer = new StringBuilder();
		StringJoiner joiner = new StringJoiner(",");
		for (CyGroup group : groups)
			joiner.add(group.getGroupNode().getSUID().toString());
		return joiner.toString();
	}
}
