package org.cytoscape.group.internal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.Set;

import org.cytoscape.application.CyUserLog;
import org.cytoscape.event.CyEventHelper;
import org.cytoscape.group.CyGroup;
import org.cytoscape.group.events.GroupAboutToBeRemovedEvent;
import org.cytoscape.group.events.GroupAboutToCollapseEvent;
import org.cytoscape.group.events.GroupAddedToNetworkEvent;
import org.cytoscape.group.events.GroupCollapsedEvent;
import org.cytoscape.group.events.GroupEdgesAddedEvent;
import org.cytoscape.group.events.GroupEdgesRemovedEvent;
import org.cytoscape.group.events.GroupNodesAddedEvent;
import org.cytoscape.group.events.GroupNodesRemovedEvent;
import org.cytoscape.model.CyColumn;
import org.cytoscape.model.CyEdge;
import org.cytoscape.model.CyIdentifiable;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.model.CyRow;
import org.cytoscape.model.CyTable;
import org.cytoscape.model.subnetwork.CyRootNetwork;
import org.cytoscape.model.subnetwork.CySubNetwork;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.model.CyNetworkViewManager;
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

public class CyGroupImpl implements CyGroup {

	final public static String CHILDREN_ATTR = "NumChildren";
	final public static String DESCENDENTS_ATTR = "NumDescendents";
	final public static String ISMETA_EDGE_ATTR = "__isMetaEdge";

	final private CyEventHelper cyEventHelper;
	final private CyGroupManagerImpl mgr;
	final private LockedVisualPropertiesManager lvpMgr;

	private CyNode groupNode;
	private Set<CyEdge> externalEdges;
	private Map<CyEdge, Set<CyEdge>> metaEdges;
	private Set<CyEdge> metaEdgeList;
	private Set<CyEdge> memberEdges;
	private CyRootNetwork rootNetwork = null;
	private Set<CyNetwork> networkSet = null;
	private Set<Long> collapseSet = null;
	private Set<Long> nodeShownSet = null;
	private Map<Long, List<CyNode>> collapsedNodes = null;
	private Set<CyEdge> externalEdgeProcessed = null;
	private Set<CyEdge> groupNodeEdges = null;
	private boolean nodeProvided = false;  // We'll need this when we destroy ourselves
	private boolean collapsing = false;
	private boolean expanding = false;
	private boolean neverCollapsed = true;

	private Map<Long, Map<CyIdentifiable, Map<String, Object>>> savedLocalValuesMap;
	private Map<Long, Map<CyIdentifiable, Map<String, Object>>> savedHiddenValuesMap;

	private static final Logger logger = LoggerFactory.getLogger(CyUserLog.NAME);

	private final Object lock = new Object();

	CyGroupImpl(final CyEventHelper eventHelper, 
				final CyGroupManagerImpl mgr,
				final LockedVisualPropertiesManager lvpMgr,
				CyNetwork network,
				CyNode node,
				List<CyNode>nodes,
				List<CyEdge>edges) {
		this.cyEventHelper = eventHelper;
		this.mgr = mgr;
		this.lvpMgr = lvpMgr;

		// long timeStamp = System.currentTimeMillis();

		this.rootNetwork = ((CySubNetwork)network).getRootNetwork();
		if (node == null) {
			this.groupNode = this.rootNetwork.addNode();
			ModelUtils.createColumnIfNeeded(this.rootNetwork.getTable(CyNode.class, CyNetwork.HIDDEN_ATTRS),
			                                "GroupNodeProvided", Boolean.class);
			this.rootNetwork.getRow(groupNode, CyNetwork.HIDDEN_ATTRS).set("GroupNodeProvided", false);
		} else {
			this.groupNode = node;

			// Either an app has provided a node, or we've just loaded
			// this from a session and the session provided the node.  We
			// need to know the difference for when we delete the group
			CySubNetwork nPointer = (CySubNetwork)groupNode.getNetworkPointer();

			Boolean nProvided = null;
			if (this.rootNetwork.getTable(CyNode.class, CyNetwork.HIDDEN_ATTRS).getColumn("GroupNodeProvided") != null &&
					this.rootNetwork.getRow(groupNode, CyNetwork.HIDDEN_ATTRS) != null)
				nProvided = this.rootNetwork.getRow(groupNode, CyNetwork.HIDDEN_ATTRS).get("GroupNodeProvided", Boolean.class);

			if (nProvided == null && nPointer != null) { 
				// This (probably) came from a session.
				nodeProvided = false;
				neverCollapsed = false;
			} else if (nProvided == null || nProvided == true) {
				nodeProvided = true;
				neverCollapsed = false;  // If someone gave us the node, they are reponsible for the NAME
			} else {
				nodeProvided = false;
			}

			ModelUtils.createColumnIfNeeded(this.rootNetwork.getTable(CyNode.class, CyNetwork.HIDDEN_ATTRS),
			                                "GroupNodeProvided", Boolean.class);
			this.rootNetwork.getRow(groupNode, CyNetwork.HIDDEN_ATTRS).set("GroupNodeProvided", nodeProvided);
		}

		this.externalEdges = new HashSet<CyEdge>();
		this.metaEdges = new HashMap<>();
		this.metaEdgeList = new HashSet<CyEdge>();
		this.memberEdges = new HashSet<CyEdge>();
		this.networkSet = new HashSet<CyNetwork>();
		this.collapseSet = new HashSet<Long>();
		this.nodeShownSet = new HashSet<Long>();
		this.collapsedNodes = new HashMap<Long, List<CyNode>>();
		this.externalEdgeProcessed = new HashSet<CyEdge>();
		this.groupNodeEdges = new HashSet<CyEdge>();
		this.savedLocalValuesMap = new HashMap<>();
		this.savedHiddenValuesMap = new HashMap<>();

		networkSet.add(rootNetwork);
		networkSet.add(network);

		if (nodes == null)
			nodes = new ArrayList<>();

		// This is merely a copy of the "nodes" list but as a set,
		// so it's fast to call the contains() method.
		Set<CyNode> nodeMap = new HashSet<>(nodes);

		// This block of code makes the distinction between internal and external edges
		// based on the edges we were given. If "edges" is null, it's our responsibility
		// to build the edge list from the parent network's edges in our group.
		if (edges != null) {
			List<CyEdge> intEdges = new ArrayList<>();
			// Remove those edges in the list that aren't attached to nodes in
			// the list.  Otherwise, we'll wind up adding nodes to the group
			// that the user didn't request.
			for (CyEdge e: edges) {
				if (nodeMap.contains(e.getSource()) && nodeMap.contains(e.getTarget())) {
					intEdges.add(e);
				} else if(e.getSource().equals(node) || e.getTarget().equals(node)) {
					memberEdges.add(e);
				} else {
					externalEdges.add(e);
				}
			}
			edges = intEdges;
		} else if (edges == null) {
			// Create the edge lists
			edges = new ArrayList<>();

			// Get all of the edges and put them in the right lists
			for (CyNode n: nodes) {
				List<CyEdge> aEdges = network.getAdjacentEdgeList(n, CyEdge.Type.ANY);
				for (CyEdge e: aEdges) {
					if (nodeMap.contains(e.getSource()) && nodeMap.contains(e.getTarget())) {
						edges.add(e);
					} else if(e.getSource().equals(node) || e.getTarget().equals(node)) {
						memberEdges.add(e);
					} else {
						// This is an external edge, which means that we need to create
						// a corresponding meta-edge
						externalEdges.add(e);
					}
				}
			}
		}

		// The group node must have a network pointer for expanding and collapsing.
		// If we were given a network pointer with the group node,
		// reflect our own internal data structures with what's in the network pointer.
		// If we were not given a network pointer, make a new subnetwork with our
		// group's contents.
		CySubNetwork np = (CySubNetwork)groupNode.getNetworkPointer();
		// If we already have a network pointer and we didn't get
		// nodes or edges, and the network pointer points to the same
		// root network, then it may have been provided by the session loader
		if (np != null && 
			edges.size() == 0 && nodes.size() == 0 &&
			np.getRootNetwork().equals(this.rootNetwork)) {

			// See if we're already collapsed: the group node is shown and the members aren't. (With compound
			// nodes an expanded group shows its group node too.)
			boolean membersShown = false;
			for (CyNode member: np.getNodeList()) {
				if (network.containsNode(member)) {
					membersShown = true;
					break;
				}
			}
			if (network.containsNode(groupNode) && !membersShown) {
				// Yes, note it
				collapseSet.add(network.getSUID());
			}

			// Edges between the group node and other nodes (other than our meta-edges) aren't
			// saved with the group, so find them again; otherwise expanding drops them (CYTOSCAPE-13148)
			for (CyEdge e: rootNetwork.getAdjacentEdgeList(groupNode, CyEdge.Type.ANY)) {
				if (!isMeta(e))
					memberEdges.add(e);
			}
		} else {
			// Create the subnetwork
			CySubNetwork groupNet = rootNetwork.addSubNetwork(nodes, edges);
			groupNode.setNetworkPointer(groupNet);
		}

		// System.out.println("Group initalized in "+(System.currentTimeMillis()-timeStamp)+"ms");

		// Update our meta-edges
		// timeStamp = System.currentTimeMillis();
		updateMetaEdges(false);
		// System.out.println("Group meta edge update took "+(System.currentTimeMillis()-timeStamp)+"ms");

		// Initialize our attributes
		// timeStamp = System.currentTimeMillis();
		updateCountAttributes(rootNetwork);
		// System.out.println("Group attribute update took "+(System.currentTimeMillis()-timeStamp)+"ms");
		// System.out.println("Created new group: "+this);
		// printGroup();
	}

	/**
	 * @see org.cytoscape.group.CyGroup#getGroupNode()
	 */
	@Override
	public CyNode getGroupNode() {
		return groupNode;
	}

	/**
	 * @see org.cytoscape.group.CyGroup#getNodeList()
	 */
	@Override
	public List<CyNode> getNodeList() {
		return getGroupNetwork().getNodeList();
	}

	/**
	 * @see org.cytoscape.group.CyGroup#getInternalEdgeList()
	 */
	@Override
	public List<CyEdge> getInternalEdgeList() {
		return getGroupNetwork().getEdgeList();
	}

	/**
	 * @see org.cytoscape.group.CyGroup#getExternalEdgeList()
	 */
	@Override
	public Set<CyEdge> getExternalEdgeList() {
		return externalEdges;
	}

	/**
	 * @see org.cytoscape.group.CyGroup#getGroupNetwork()
	 */
	@Override
	public CySubNetwork getGroupNetwork() {
		return (CySubNetwork)groupNode.getNetworkPointer();
	}

	/**
	 * @see org.cytoscape.group.CyGroup#addNode()
	 */
	private void addNode(CyNode node) {
		synchronized (lock) {
			// System.out.println("node "+node+" added to "+this.toString());
			if (!rootNetwork.containsNode(node))
				throwIllegalArgumentException("Can only add a node in the same network tree");
			getGroupNetwork().addNode(node);
		}
	}

	/**
	 * @see org.cytoscape.group.CyGroup#addInternalEdge()
	 */
	private void addInternalEdge(CyEdge edge) {
		synchronized (lock) {
			// System.out.println("edge "+edge+" added as internal edge to "+this.toString());
			if (!rootNetwork.containsEdge(edge))
				throwIllegalArgumentException("Can only add an edge in the same network tree");
			getGroupNetwork().addEdge(edge);
		}
	}

	/**
	 * @see org.cytoscape.group.CyGroup#addExternalEdge()
	 */
	protected void addExternalEdge(CyEdge edge) {
		synchronized (lock) {
			// System.out.println("edge "+edge+" added as external edge to "+this.toString());
			if (!rootNetwork.containsEdge(edge))
				throwIllegalArgumentException("Can only add an edge in the same network tree");
			if (!externalEdges.contains(edge)) {
				// System.out.println("Adding external edge "+edge+" to group "+this.toString());
				externalEdges.add(edge);
			}
		}
	}

	private void addMemberEdge(CyEdge edge) {
		synchronized (lock) {
			if (!rootNetwork.containsEdge(edge))
				throwIllegalArgumentException("Can only add an edge in the same network tree");
			if (groupNode == null)
				throwIllegalArgumentException("Cannot add member edge without a group node");
			if (!edge.getSource().equals(groupNode) && !edge.getTarget().equals(groupNode))
				throwIllegalArgumentException("Cannot member edge whose source or target is not the group node");
			if (!memberEdges.contains(edge))
				memberEdges.add(edge);
		}
	}

	/**
	 * @see org.cytoscape.group.CyGroup#addNodes()
	 */
	@Override
	public void addNodes(List<CyNode> nodes) {
		synchronized (lock) {
			// System.out.println("Adding nodes: "+nodes+" to group "+this.toString());
			// printGroup();
			for (CyNode n: nodes) {
				if (!rootNetwork.containsNode(n))
					throwIllegalArgumentException("Can only add a node in the same network tree");

				addNode(n);

				List<CyEdge> adjacentEdges = 
					new ArrayList<>(rootNetwork.getAdjacentEdgeList(n, CyEdge.Type.ANY));

				for (CyEdge edge: adjacentEdges) {
					// System.out.println("Looking at edge: "+edge);
					final CyNode source = edge.getSource();
					final CyNode target = edge.getTarget();
					if (metaEdgeList.contains(edge)) {
						rootNetwork.removeEdges(Collections.singletonList(edge));
						continue;
					}
					if (getGroupNetwork().containsNode(source) && getGroupNetwork().containsNode(target)) {
						addInternalEdge(edge);
						if (externalEdges.contains(edge)) {
							// This was an external edge, now it's internal
							externalEdges.remove(edge);
						}
					} else if (groupNode != null && (source.equals(groupNode) || target.equals(groupNode)) && !isMeta(edge)) {
						// System.out.println("Adding "+edge+" as member edge");
						addMemberEdge(edge);
					} else {
						addExternalEdge(edge);
					}
				}
			}
			updateMetaEdges(false);
			for (CyNetwork net: networkSet) {
				updateCountAttributes(net);
			}

			// System.out.println("Added nodes: "+nodes+" to group "+this.toString());
			// printGroup();
		}

		cyEventHelper.flushPayloadEvents();
//		cyEventHelper.fireEvent(new GroupNodesAddedEvent(CyGroupImpl.this, nodes));
	}

	/**
	 * @see org.cytoscape.group.CyGroup#addEdges()
	 */
	@Override
	public void addEdges(List<CyEdge> edges) {
		synchronized (lock) {
			boolean updateMeta = false;
			for (CyEdge edge: edges) {
				// First, make sure we aren't the ones who added the edge!
				/*
				if (metaEdges.containsKey(edge) || externalEdges.contains(edge) || metaEdges.values().contains(edge))
					continue;
				*/
				CyNode source = edge.getSource();
				CyNode target = edge.getTarget();
				if(getGroupNetwork().containsNode(source) && getGroupNetwork().containsNode(target)) {
					getGroupNetwork().addEdge(edge);
				} else if (groupNode != null && (source.equals(groupNode) || target.equals(groupNode))
				           && !isMeta(edge)) {
					memberEdges.add(edge);
				} else if (getGroupNetwork().containsNode(source) || getGroupNetwork().containsNode(target)) {
					if (!metaEdgeList.contains(edge)) {
						externalEdges.add(edge);
						updateMeta = true;
					}
				} else {
					// System.out.println("WARNING: Attempted to add edge '"+edge.toString()+"' which has no node in the group");
					// throwIllegalArgumentException("Attempted to add edge '"+edge.toString()+"' which has no node in the group");
					continue;
				}
			}
			if (updateMeta) {
				updateMetaEdges(true);
			}
			// printGroup();
		}
//		cyEventHelper.fireEvent(new GroupEdgesAddedEvent(CyGroupImpl.this, edges));
	}

	/**
	 * @see org.cytoscape.group.CyGroup#removeNodes()
	 */
	@Override
	public void removeNodes(List<CyNode> nodes) {
		synchronized (lock) {
			List<CyEdge> netEdges = new ArrayList<>();
			for (CyNode node: nodes) {
				List<CyEdge> edges = rootNetwork.getAdjacentEdgeList(node, CyEdge.Type.ANY);
				for (CyEdge edge: edges) {
					if (externalEdges.contains(edge))
						externalEdges.remove(edge);
					else if (memberEdges.contains(edge))
						memberEdges.remove(edge);
					else {
						netEdges.add(edge);
					}
				}
			}
			if (netEdges.size() > 0)
				getGroupNetwork().removeEdges(netEdges);
			getGroupNetwork().removeNodes(nodes);
			updateMetaEdges(false);
			for (CyNetwork net: networkSet) {
				updateCountAttributes(net);
			}
		}
//		cyEventHelper.fireEvent(new GroupNodesRemovedEvent(CyGroupImpl.this, nodes));
	}

	/**
	 * @see org.cytoscape.group.CyGroup#removeEdges()
	 */
	@Override
	public void removeEdges(List<CyEdge> edges) {
		// System.out.println("RemoveEdges");
		Thread.dumpStack();
		synchronized (lock) {
			List<CyEdge> netEdges = new ArrayList<>();
			for (CyEdge edge: edges) {
				if (getGroupNetwork().containsEdge(edge)) {
					netEdges.add(edge);
				} else if (externalEdges.contains(edge)) {
					externalEdges.remove(edge);
					if (metaEdges.containsKey(edge)) {
						for (CyEdge metaEdge: metaEdges.get(edge))
							metaEdgeList.remove(metaEdge);
						metaEdges.remove(edge);
					}
				} else if (metaEdgeList.contains(edge)) {
					removeMetaEdge(edge);
				} else if (memberEdges.contains(edge))
					memberEdges.remove(edge);
			}
			if (netEdges.size() > 0) {
				getGroupNetwork().removeEdges(netEdges);
			}
		}

//		cyEventHelper.fireEvent(new GroupEdgesRemovedEvent(CyGroupImpl.this, edges));
	}

	/**
	 * @see org.cytoscape.group.CyGroup#getRootNetwork()
	 */
	@Override
	public CyRootNetwork getRootNetwork() {
		return this.rootNetwork;
	}

	/**
 	 * @see org.cytoscape.group.CyGroup#getNetworkSet()
 	 */
	@Override
	public Set<CyNetwork> getNetworkSet() {
		return networkSet;
	}

	/**
 	 * @see org.cytoscape.group.CyGroup#isInNetwork()
 	 */
	@Override
	public boolean isInNetwork(CyNetwork network) {
		return networkSet.contains(network);
	}

	/**
 	 * @see org.cytoscape.group.CyGroup#addGroupToNetwork()
 	 */
	@Override
	public void addGroupToNetwork(CyNetwork network) {
		synchronized (lock) {
			// First, we need to make sure this network is in the same
			// root network as the group node
			if (!inSameRoot(network))
				throwIllegalArgumentException("Network not in same root network as group");

			if(!networkSet.contains(network))
				networkSet.add(network);
		}
		// Notify
		cyEventHelper.fireEvent(new GroupAddedToNetworkEvent(CyGroupImpl.this, network));
	}

	/**
 	 * @see org.cytoscape.group.CyGroup#removeGroupFromNetwork()
 	 */
	@Override
	public void removeGroupFromNetwork(CyNetwork network) {
		// Notify
		cyEventHelper.fireEvent(new GroupAboutToBeRemovedEvent(CyGroupImpl.this, network));

		synchronized (lock) {
			if(networkSet.contains(network))
				networkSet.remove(network);
		}
	}

	/**
	 * @see org.cytoscape.group.CyGroup#collapse()
	 */
	@Override
	public void collapse(CyNetwork net) {
		CySubNetwork subnet;
		CyNetwork groupNet;

		// System.out.println("Collapsing:");
		// printGroup();

		synchronized (lock) {
			// System.out.println("collapse "+this.toString()+" in net "+net.toString()+": isCollapsed = "+isCollapsed(net));
			// System.out.println("External edges: ");
			// for (CyEdge edge: externalEdges)
			// 	System.out.println("    "+edge);
			// System.out.println("Meta edges: ");
			// for (CyEdge edge: metaEdges.values())
			// 	System.out.println("    "+edge);

			// printGroup();
			if (isCollapsed(net))
				return; // Already collapsed

			if (!networkSet.contains(net))
				return; // We're not in that network

			subnet = (CySubNetwork) net;
			groupNet = groupNode.getNetworkPointer();

			// First collapse any children that are groups
			for (CyNode node: getNodeList()) {
				// Check to see if this is a group, and if it is in our network.  If it's
				// not in our network, it might have been collapsed by another group
				if (mgr.isGroup(node, net)) {
					final CyGroup gn = mgr.getGroup(node, net);

					if (!gn.isCollapsed(net)) {
						// Yes, collapse it
						gn.collapse(net);
					}
				}
			}
		}

		// Now collapse ourselves
		cyEventHelper.fireEvent(new GroupAboutToCollapseEvent(CyGroupImpl.this, net, true));
		collapsing = true;

		// Since we're going to hide our nodes and edges, we probably shouldn't
		// force these to redraw while we're collapsing.  It causes a significant
		// performance hit if we do.
		cyEventHelper.silenceEventSource(net.getDefaultNodeTable());
		cyEventHelper.silenceEventSource(net.getDefaultEdgeTable());
		synchronized (lock) {
			// Deselect all of the nodes
			for (CyNode node: getNodeList()) {
				if (net.containsNode(node))
					net.getRow(node).set(CyNetwork.SELECTED, Boolean.FALSE);
			}

			// Deselect all of our internal edges
			for (CyEdge edge: getInternalEdgeList()) {
				if (net.containsEdge(edge))
					net.getRow(edge).set(CyNetwork.SELECTED, Boolean.FALSE);
			}

			// Deselect all of our member edges
			for (CyEdge edge: memberEdges) {
				if (net.containsEdge(edge))
					net.getRow(edge).set(CyNetwork.SELECTED, Boolean.FALSE);
			}
		}

		// Make sure to restore any of our existing metaEdges
		for (CyEdge e: metaEdges.keySet()) {
			for (CyEdge metaEdge: metaEdges.get(e))
				rootNetwork.restoreEdge(metaEdge);
		}

		List<CyNode> nodes;
		synchronized (lock) {
			// Deselect all of our external edges, and check for any possible
			// collapsed partner groups
			ListIterator<CyEdge> iterator = (new ArrayList<>(externalEdges)).listIterator();
			while (iterator.hasNext()) {
				CyEdge edge = iterator.next();
				if (net.containsEdge(edge)) {
					net.getRow(edge).set(CyNetwork.SELECTED, Boolean.FALSE);
				} else if (!externalEdgeProcessed.contains(edge)) {
					// See if a partner node got collapsed
					CyNode node = getPartner(edge);
					if (!net.containsNode(node) && !mgr.getGroupsForNode(node).isEmpty()) {
						for (CyGroup group: mgr.getGroupsForNode(node)) {
							if (!group.equals(this)) {
								// Create our meta-edge
								CyEdge metaEdge = null;
	 							metaEdge = createMetaEdge(edge, group.getGroupNode(), groupNode);
								// System.out.println("Created new meta edge: "+metaEdge.getSUID()+": "+metaEdge);
								addMetaEdge(edge, metaEdge);

								// Get the reciprocal edges
								addPartnerMetaEdges(net, edge, group, metaEdge);

								// Get the external edges and make them part of our external
								ListIterator<CyEdge> edgeIterator = (new ArrayList<>(group.getExternalEdgeList())).listIterator();
								while (edgeIterator.hasNext()) {
									CyEdge partnerEdge = edgeIterator.next();
									CyEdge partnerMetaEdge = null;
									if (groupNet.containsNode(partnerEdge.getSource())) {
										partnerMetaEdge = createMetaEdge(partnerEdge, partnerEdge.getTarget(), groupNode);
										// System.out.println("Created new partner meta edge: "+partnerMetaEdge.getSUID()+": "+partnerMetaEdge);
									} else if (groupNet.containsNode(partnerEdge.getTarget())) {
										partnerMetaEdge = createMetaEdge(partnerEdge, partnerEdge.getSource(), groupNode);
										// System.out.println("Created new partner meta edge: "+partnerMetaEdge.getSUID()+": "+partnerMetaEdge);
									}
									if (partnerMetaEdge != null) {
										((CyGroupImpl)group).addMetaEdge(partnerEdge, partnerMetaEdge);
									}
								}
							}
						}
					}
					externalEdgeProcessed.add(edge);
				}
			}
			cyEventHelper.unsilenceEventSource(net.getDefaultNodeTable());
			cyEventHelper.unsilenceEventSource(net.getDefaultEdgeTable());

			// Only collapse nodes that are actually in our
			// network.  This checks for nodes that are in
			// multiple groups.
			nodes = new ArrayList<>();
			for (CyNode node: getNodeList()) {
				if (net.containsNode(node)) {
					nodes.add(node);
				} else {
					// This node may be in multiple groups, ours and at least one
					// other, or it has been removed.  We need to add a meta-edge 
					// to that node in case we expand it, and potentially remove 
					// a meta-edge that might not apply
					List<CyGroup> otherGroups = mgr.getGroupsForNode(node);

					// Make sure someone didn't remove it
					if (otherGroups == null || otherGroups.size() == 0) continue;
					/*
					for (CyGroup group: otherGroups) {
						if (!((CyGroupImpl)group).equals(this)) {
							// Find any internal edges that point to this node
							for (CyEdge edge: groupNet.getAdjacentEdgeList(node, CyEdge.Type.ANY)) {
								// If this node has an internal edge, add a meta-edge to it
								CyEdge metaEdge = createMetaEdge(edge, node, groupNode);
								// ((CyGroupImpl)group).addExternalEdge(metaEdge);
								// TODO: Need to deal with unnecessary meta-edge
							}
						}
					}
					*/
				}
			}
			// System.out.println(nodes.size()+" nodes to collapse: "+nodes);
			collapsedNodes.put(net.getSUID(), nodes);
		}

		// We flush our events to renderers can process any edge
		// creation events before we start removing things...
		cyEventHelper.flushPayloadEvents();

		// Remove all of the nodes from the target network:
		// But first, Save their locked visual properties values...
		final CyNetworkViewManager netViewMgr = mgr.getService(CyNetworkViewManager.class);
		final Collection<CyNetworkView> netViewList = netViewMgr.getNetworkViews(subnet);

		for (CyNode n: nodes) {
			lvpMgr.saveLockedValues(n, netViewList);
			saveLocalAttributes(net, n);

			for (CyEdge e : subnet.getAdjacentEdgeList(n, CyEdge.Type.ANY)) {
				lvpMgr.saveLockedValues(e, netViewList);
				saveLocalAttributes(net, e);
			}
		}

		
		// causes external edges to be removed as well
		subnet.removeNodes(nodes);
		// Make sure the external edges don't get auto-deleted
		for(CyEdge edge : externalEdges) {
			subnet.getRootNetwork().restoreEdge(edge);
		}
		// Nor the edges between the group node and its members, or a session saved while
		// the group is collapsed loses them (CYTOSCAPE-13148)
		for (CyEdge edge : memberEdges) {
			subnet.getRootNetwork().restoreEdge(edge);
		}

		final Set<CyIdentifiable> addedElements = new HashSet<>();

		synchronized (lock) {
			if (net.containsNode(groupNode)) {
				// System.out.println("Network contains group node!");
				nodeShownSet.add(net.getSUID());
			}

			// Add the group node and its edges to the target network.
			// If we have member edges, or the node already exists in
			// the network, then the group node didn't
			// go away so we don't have to add it back in here
			// System.out.println("Adding group node.  memberEdges.size() = "+
			//                    memberEdges.size()+" and nodeShownSet = "+nodeShownSet.contains(net.getSUID()));
			if (memberEdges.size() == 0 && !nodeShownSet.contains(net.getSUID())) {
				subnet.addNode(groupNode);
				addedElements.add(groupNode);

				// Now add the edges for the group node
				// List<CyEdge> groupNodeEdges = rootNetwork.getAdjacentEdgeList(groupNode, CyEdge.Type.ANY);

				for (CyEdge e: groupNodeEdges) {
					// I have no idea why this would be necessary, but it is....
					if (subnet.containsEdge(e)) {
						// Save edge's locked visual properties values before they are removed
						lvpMgr.saveLockedValues(e, netViewList);
						saveLocalAttributes(net, e);
						subnet.removeEdges(Collections.singletonList(e));
						rootNetwork.restoreEdge(e); // But don't loose track of it...
					}

					if (subnet.containsNode(e.getSource()) && subnet.containsNode(e.getTarget())) {
						subnet.addEdge(e);
						addedElements.add(e);
					}
				}
			}

			// Add the meta-edges
			for (CyEdge e: getMetaEdgeList()) {
				// System.out.println("Adding metaedge: "+e);
				// The same meta-edge might represent multiple edges
				if (subnet.containsEdge(e)) {
					continue;
				}
				if (subnet.containsNode(e.getSource()) && subnet.containsNode(e.getTarget())) {
					// We need to be a bit careful here.  If we're using compound nodes, the node will
					// exist, but we don't want to add the metaedge to it if it's expanded
					CyNode partner = getPartner(e); // get the partner node
					if (!mgr.isGroup(partner, net) || ((CyGroupImpl)mgr.getGroup(partner,net)).isCollapsed(net)) {
						subnet.addEdge(e);
						addedElements.add(e);
						nameMetaEdge(e, e.getSource(), e.getTarget());
						copyEdgeName(subnet, e);
					}
				} 
			}

			collapseSet.add(net.getSUID());

			// Update attributes
			updateCountAttributes(net);
		}

		cyEventHelper.flushPayloadEvents();  // Make sure the view "hears" about all of the changes...

		// Restore locked visual property values of added nodes/edges
		lvpMgr.setLockedValues(netViewList, addedElements);
		restoreLocalAttributes(net, addedElements);

		// OK, all done
		collapsing = false;
		cyEventHelper.fireEvent(new GroupCollapsedEvent(CyGroupImpl.this, net, true));
		// System.out.println("collapsed "+this.toString()+" in net "+net.toString()+": isCollapsed = "+isCollapsed(net));
		// printGroup();

		// System.out.println("Collapsed:");
		// printGroup();
	}

	/**
	 * @see org.cytoscape.group.CyGroup#expand()
	 */
	@Override
	public void expand(CyNetwork net) {

		// System.out.println("Expanding:");
		// printGroup();

		synchronized (lock) {
			// System.out.println("expand "+this.toString()+" in net "+net.toString()+": isCollapsed = "+isCollapsed(net));
			// System.out.println("External edges: ");
			// for (CyEdge edge: externalEdges)
			// 	System.out.println("    "+edge);
			// System.out.println("Meta edges: ");
			// for (CyEdge edge: metaEdges.values())
			// 	System.out.println("    "+edge);

			if (!isCollapsed(net))
				return; // Already expanded

			if (!networkSet.contains(net))
				return; // We're not in that network
		}

		expanding = true;
		cyEventHelper.fireEvent(new GroupAboutToCollapseEvent(CyGroupImpl.this, net, false));

		CySubNetwork subnet = (CySubNetwork) net;
		List<CyNode> nodes;
		synchronized (lock) {
			// Get the list of nodes we collapsed in this net
			nodes = collapsedNodes.get(net.getSUID());

			// If we were just restored as part of a session, we will be "collapsed", but
			// not really collapsed cleanly, so our collapsedNodes map will not (yet) be
			// initialized.  Handle this special case here
			if (nodes == null) {
				nodes = getNodeList();
			}
		}

		boolean groupNodeShown = nodeShownSet.contains(net.getSUID());

		// Make sure the group node isn't selected
		if (!groupNodeShown && net.containsNode(groupNode)) {
			cyEventHelper.silenceEventSource(net.getDefaultNodeTable());
			net.getRow(groupNode).set(CyNetwork.SELECTED, Boolean.FALSE);
			cyEventHelper.unsilenceEventSource(net.getDefaultNodeTable());
		}

		// Expand it.

		final CyNetworkViewManager netViewMgr = mgr.getService(CyNetworkViewManager.class);
		final Collection<CyNetworkView> netViewList = netViewMgr.getNetworkViews(net);
		final Set<CyIdentifiable> addedElements = new HashSet<>();

		synchronized (lock) {
			// Remove the group node from the target network only if
			// there are no member edges. If there were member edges,
			// the group node did not go away.
			if (memberEdges.size() == 0 && !groupNodeShown) {
				// First, get all of the group node's edges
				List<CyEdge> groupEdges = subnet.getAdjacentEdgeList(groupNode, CyEdge.Type.ANY);

				// Save group node's locked visual properties values before they are removed
				lvpMgr.saveLockedValues(groupNode, netViewList);
				saveLocalAttributes(net, groupNode);

				for (CyEdge e : groupEdges) {
					lvpMgr.saveLockedValues(e, netViewList);
					saveLocalAttributes(net, e);
				}

				groupNodeEdges = new HashSet<>();
				// Now, see which of these groupEdges aren't meta-edges
				for (CyEdge edge: groupEdges) {
					if (!isMeta(edge))
						groupNodeEdges.add(edge);
				}

				// Remove the group node, if we're supposed to
				if (!nodeShownSet.contains(subnet.getSUID())) {
					List<CyEdge> groupNodeEdges = subnet.getAdjacentEdgeList(groupNode, CyEdge.Type.ANY);
					subnet.removeNodes(Collections.singletonList(groupNode));
					rootNetwork.restoreNode(groupNode);
					for (CyEdge e: groupNodeEdges)
						rootNetwork.restoreEdge(e);
				}
			}

			// Add all of the member nodes and edges in
			for (CyNode n: nodes) {
				subnet.addNode(n);
				addedElements.add(n);
			}
		}

		cyEventHelper.flushPayloadEvents(); // Make sure everyone knows about all of our changes!

		synchronized (lock) {
			// Add all of the interior edges in
			for (CyEdge e: getInternalEdgeList()) {
				if (subnet.containsNode(e.getSource()) && subnet.containsNode(e.getTarget())) {
					subnet.addEdge(e);
					addedElements.add(e);
				}
			}

			// Add all of the exterior edges in
			for (CyEdge e: getExternalEdgeList()) {
				// We need to be careful to only add the edge in
				// if both the edge and the target are available
				// since the target node might have been part of a
				// collapsed group
				if (subnet.containsNode(e.getSource()) && subnet.containsNode(e.getTarget())) {
					// We need to be a bit careful here.  The source or the target might be a compound
					// node, so if we're a metaedge, we might not want to show it.
					/*
					if (isMeta(e) && (mgr.isGroup(e.getSource(), net) || mgr.isGroup(e.getTarget(), net))) {
						// OK, it's a meta-edge and either the source or target is a group
						CyGroup partnerGroup;
						if (mgr.isGroup(e.getSource(), net))
							partnerGroup = mgr.getGroup(e.getSource(), net);
						else
							partnerGroup = mgr.getGroup(e.getTarget(), net);

						if (!partnerGroup.isCollapsed(net))
							continue;
					}
					*/
					subnet.addEdge(e);
					addedElements.add(e);
				}
			}

			// Finally, some of our meta-edges represent connections from
			// our nodes to collapsed groups.  Add those in
			// System.out.println("Adding meta edges");
			for (CyEdge e: getMetaEdgeList()) {
				// System.out.println("Adding meta edge "+e);
				if (subnet.containsNode(e.getSource()) && subnet.containsNode(e.getTarget())) {
					// System.out.println("We have source and target");
					CyNode partnerNode = getPartner(e);
					if (partnerNode != null && mgr.isGroup(partnerNode, net)) {
						// System.out.println("Partner is a group");
						CyGroupImpl partnerGroup = (CyGroupImpl)mgr.getGroup(partnerNode, net);
						if (!partnerGroup.isCollapsed(net)) {
							// System.out.println("Partner is expanded");
							continue;
						} else {
							// System.out.println("Partner is collapsed");
						}
					}
					// System.out.println("Adding the edge");
					subnet.addEdge(e);
					addedElements.add(e);
				}
			}

			// Add all of the member edges in
			for (CyEdge e: memberEdges) {
				if (subnet.containsNode(e.getSource()) && subnet.containsNode(e.getTarget())) {
					subnet.addEdge(e);
					addedElements.add(e);
				}
			}
		}

		cyEventHelper.flushPayloadEvents(); // Make sure everyone knows about all of our changes!

		// Restore locked visual property values of added nodes/edges
		lvpMgr.setLockedValues(netViewList, addedElements);
		restoreLocalAttributes(net, addedElements);

		synchronized (lock) {
			collapseSet.remove(net.getSUID());
			collapsedNodes.remove(net.getSUID());
		}

		// Finish up
		cyEventHelper.fireEvent(new GroupCollapsedEvent(CyGroupImpl.this, net, false));
		expanding = false;

		// System.out.println("Expanded:");
		// printGroup();
	}

	/**
	 * @see org.cytoscape.group.CyGroup#isCollapsed()
	 */
	@Override
	public boolean isCollapsed(CyNetwork net) {
		synchronized (lock) {
			return collapseSet.contains(net.getSUID());
		}
	}

	/**
	 * Internal method to allow other parts of the group code
	 * to specifically modify whether this group thinks it is
	 * collapsed or not.  This is used by the compound node
	 * code in particular.
	 */
	public void setCollapsed(CyNetwork net, boolean collapsed) {
		synchronized (lock) {
			if (collapsed && !collapseSet.contains(net.getSUID()))
				collapseSet.add(net.getSUID());
			if (!collapsed && collapseSet.contains(net.getSUID()))
				collapseSet.remove(net.getSUID());
		}
	}

	/**
	 * Internal method to allow other parts of the group code
	 * to tell this group that it's specifically supposed to
	 * leave the group node showing at all times.
	 * This is used by the compound node code in particular.
	 */
	public void setGroupNodeShown(CyNetwork net, boolean showGroupNode) {
		// System.out.println("Setting group node shown to "+showGroupNode);
		// Thread.dumpStack();
		synchronized (lock) {
			if (showGroupNode && !nodeShownSet.contains(net.getSUID())) {
				// System.out.println("Setting node shown to true");
				nodeShownSet.add(net.getSUID());
			}
			if (!showGroupNode && nodeShownSet.contains(net.getSUID())) {
				nodeShownSet.remove(net.getSUID());
			}
		}
	}

	/**
 	 * Destroy this group. This will destroy the subnetwork, all metaEdges, and 
 	 * the group node (if we created it).  This is meant to be called from the
 	 * CyGroupManager, only.
 	 */
	public void destroyGroup() {
		final CySubNetwork groupNet = getGroupNetwork();

		synchronized (lock) {
			if (groupNet != null) {
				for (CyNetwork net: networkSet)
					expand(net);

				// Destroy the subNetwork
				rootNetwork.removeSubNetwork(groupNet);
				groupNode.setNetworkPointer(null);
			}

			// Release all of our external edges
			externalEdges.clear();

			if (groupNet != null) {
				// Remove all of our metaEdges from the root network
				for (Set<CyEdge> edges: metaEdges.values())
					rootNetwork.removeEdges(edges);
				metaEdges.clear();
				metaEdgeList.clear();

				// If our group node was not provided, destroy it if it doesn't have any member edges
				if (!nodeProvided && rootNetwork.containsNode(groupNode) && memberEdges.size() == 0) {
					for (CyNetwork net: networkSet)
						net.removeNodes(Collections.singletonList(groupNode));
					rootNetwork.removeNodes(Collections.singletonList(groupNode));
				}
			}

			networkSet.clear();
			collapseSet.clear();
			savedLocalValuesMap.clear();
			savedHiddenValuesMap.clear();
		}
		cyEventHelper.flushPayloadEvents();
	}

	protected void addMetaEdge(CyEdge edge, Set<CyEdge> metaEdges) {
			for (CyEdge metaEdge: metaEdges)
				addMetaEdge(edge, metaEdge);
	}

	protected void addMetaEdge(CyEdge edge, CyEdge metaEdge) {
		synchronized (lock) {
			if (!metaEdges.containsKey(edge)) {
				Set<CyEdge> metaSet = new HashSet<>();
				metaEdges.put(edge, metaSet);
			}
			metaEdges.get(edge).add(metaEdge);
			metaEdgeList.add(metaEdge);
		}
	}

	protected void removeMetaEdge(CyEdge edge) {
		// System.out.println("removeMetaEdge");
		synchronized (lock) {
			if (!metaEdges.containsValue(edge))
				for (CyEdge metaKey: metaEdges.keySet()) {
					for (CyEdge metaEdge: metaEdges.get(metaKey)) {
						if (metaEdge.equals(edge)) {
							metaEdges.get(metaKey).remove(edge);
							if (metaEdges.get(metaKey).size() == 0)
								metaEdges.remove(metaKey);
						}
					}
				}
				metaEdgeList.remove(edge);
		}
	}

	public Map<CyEdge, Set<CyEdge>> getMetaEdgeMap() {
		return metaEdges;
	}

	public Collection<CyEdge> getMetaEdgeList() {
		synchronized (lock) {
			return metaEdgeList;
		}
	}

	public void removeMemberEdges() {
		Set<CyEdge> edgesToRemove = new HashSet<>(memberEdges);

		for (CyNetwork network: networkSet) {
			network.removeEdges(edgesToRemove);
		}

		rootNetwork.removeEdges(edgesToRemove);
		memberEdges.clear();
	}

	protected Set<CyEdge> getMetaEdges(CyEdge edge) {
		synchronized (lock) {
			if (metaEdges.containsKey(edge))
				return metaEdges.get(edge);
			return null;
		}
	}

	@Override
	public String toString() {
		return "Group: groupNode: "+groupNode+" with "+getGroupNetwork().getNodeCount()+" nodes, "+
						getGroupNetwork().getEdgeCount()+" internal edges and "+externalEdges.size()+" external edges";
	}

	private boolean inSameRoot(CyNetwork network) {
		CyRootNetwork root = ((CySubNetwork) network).getRootNetwork();
		if (!root.equals(rootNetwork))
			return false;
		return true;
	}

	private	void throwIllegalArgumentException(String message) {
		throw new IllegalArgumentException(message);
	}

  /**
	 * This method is the central method for the creation and maintenance of a
	 * meta-node.  Essentially, it is responsible for creating all of the meta-edges
	 * that connect this meta-node to external nodes.
	 *
	 * Basic approach:
	 *  for each external edge:
	 *	add a meta-edge to the parter
	 *	if the partner is a group and the group is in our network:
	 *	  add ourselves to the group's outer edges list (recursively)
	 *	  add ourselves to the partner's meta edge list
	 *	if the partner is in a group:
	 *	  add ourselves to the group's meta edge list
	 */
	private void updateMetaEdges(boolean ignoreMetaEdges) {
		synchronized (lock) {
		  // System.out.println("Updating metaEdges: ignoreMetaEdges = "+ignoreMetaEdges);
			metaEdges = new HashMap<>();
			Set<CyGroup> partnersSeen = new HashSet<CyGroup>();

//			long simpleMeta = 0L;
//			long recursiveMeta1 = 0L;
//			long recursiveMeta2 = 0L;

			// System.out.println(this.toString()+" updating meta edges");

			// We need to use a list iterator because we might need to add new
			// edges to our outer edge list and we want to add them to the
			// iterator to re-examine them
			ListIterator<CyEdge> iterator = (new ArrayList<CyEdge>(externalEdges)).listIterator();
			while (iterator.hasNext()) {
				// long timeStamp = System.currentTimeMillis();
				CyEdge edge = iterator.next();
				CyNode node = getPartner(edge);

				// System.out.println(this.toString()+" outer edge = "+edge.toString());

				if (ignoreMetaEdges && isMeta(edge)) {
					this.addMetaEdge(edge, edge);
					continue;
				}

				// If the edge is already on our group node, don't create a metaedge for it
				if (edge.getSource() == groupNode || edge.getTarget() == groupNode)
					continue;

				// If our group node already points to this node, and we're collapsed, we may
				// be adding a new edge from the XGMML reader.  Not a clean special case,
				// but there you have it...
				if (rootNetwork.containsEdge(edge.getSource(), groupNode)
					  && metaAlreadyExists(edge.getSource(), groupNode)) {
					this.addMetaEdge(edge, getMetaEdge(edge.getSource(), groupNode));
					continue;
				}

				if (rootNetwork.containsEdge(groupNode, edge.getTarget())
					  && metaAlreadyExists(groupNode, edge.getTarget())) {
					this.addMetaEdge(edge, getMetaEdge(groupNode, edge.getTarget()));
					continue;
				}

				// Create the meta-edge to the external node, but maintain the directionality
				// of the original edge
				CyEdge metaEdge = createMetaEdge(edge, node, groupNode);
				if (metaEdge == null)
					continue;
				// System.out.println("MetaEdge: "+metaEdge.getSUID()+": "+metaEdge);
				this.addMetaEdge(edge, metaEdge);

				// simpleMeta += System.currentTimeMillis()-timeStamp;

				for (CyNetwork net: networkSet) {
					// timeStamp = System.currentTimeMillis();
					if (net.equals(rootNetwork))
						continue;

					// Is the partner a group?
					CyGroup metaPartner = mgr.getGroup(node, net);
					if (metaPartner != null && !partnersSeen.contains(metaPartner)) {
						// Recursively add links to the appropriate children
						// System.out.println("Adding partner edges for "+metaPartner);
						addPartnerEdges(metaPartner, net, partnersSeen);
						((CyGroupImpl)metaPartner).addMetaEdge(edge, metaEdge);
					}
					// recursiveMeta1 += System.currentTimeMillis()-timeStamp;
					// timeStamp = System.currentTimeMillis();

					// Now, handle the case where the partner is a member of one or more groups
					List<CyGroup> nodeGroups = mgr.getGroupsForNode(node);
					if (nodeGroups != null && nodeGroups.size() > 0) {
						// TODO: Should we skip this and handle this at collapse/expand time?
						for (CyGroup partnerGroup: nodeGroups) {
							if (!partnerGroup.getNetworkSet().contains(net))
								continue;
							// System.out.println("Adding partner meta edges for "+partnerGroup);
							((CyGroupImpl)partnerGroup).addMetaEdge(edge, metaEdge);
						}
					}
					// recursiveMeta2 += System.currentTimeMillis()-timeStamp;
				}
			}
			// System.out.println("Simple Meta processing took: "+simpleMeta+"ms");
			// System.out.println("Recursive (partner edge) processing took: "+recursiveMeta1+"ms");
			// System.out.println("Recursive (partner meta edge) processing took: "+recursiveMeta2+"ms");
		}
	}

	protected int getDescendents(CyNetwork net) {
		int nDescendents = getGroupNetwork().getNodeCount();
		for (CyNode node: getGroupNetwork().getNodeList()) {
			CyGroup group = mgr.getGroup(node, net);
			if (group != null)
				nDescendents += ((CyGroupImpl)group).getDescendents(net);
		}
		return nDescendents;
	}

	// Find the edge in our partner that links to us
	protected void addPartnerEdges(CyGroup metaPartner, CyNetwork net, Set<CyGroup> partnersSeen) {
		Set<CyEdge> partnerEdges = metaPartner.getExternalEdgeList();
		Set<CyEdge> newEdges = new HashSet<CyEdge>();

		synchronized (lock) {
			// XXX Performance hog XXX
			for (CyEdge edge: partnerEdges) {
				// System.out.println("Looking at partner edge: "+edge.toString());
				CyNode source = edge.getSource();
				CyNode target = edge.getTarget();
				CyNode partner = null;
				boolean directed = edge.isDirected();
				if (getGroupNetwork().containsNode(target)) {
					target = groupNode;
					partner = source;
				} else if (getGroupNetwork().containsNode(source)) {
					source = groupNode;
					partner = target;
				} else {
					continue;
				}

				if (source == target)
					continue;

				// Create a new edge
				CyEdge newEdge = null;
				if (!rootNetwork.containsEdge(source, target)) {
					newEdge = rootNetwork.addEdge(source, target, directed);
					newEdges.add(newEdge);
					// System.out.println("   ... it points to us -- created new edge: "+newEdge.toString());
				}

				externalEdges.add(edge);

				CyGroup partnerMeta = mgr.getGroup(partner, net);
				if (partnerMeta != null && !partnersSeen.contains(partnerMeta)) {
					// System.out.println("Adding partner edges for "+partnerMeta.toString());
					partnersSeen.add(partnerMeta);
					addPartnerEdges(partnerMeta, net, partnersSeen);
					// System.out.println("Done adding partner edges for "+partnerMeta.toString());
				}

				if (newEdge != null)
					addMetaEdge(edge, newEdge);
			}
		}

		// for (CyEdge edge: newEdges) { ((CyGroupImpl)metaPartner).addExternalEdge(edge); }
	}

	private CyEdge createMetaEdge(CyEdge edge, CyNode node, CyNode groupNode) {
		CyEdge metaEdge = null;
		CyNode source = null;
		CyNode target = null;

		// Reuse an existing meta-edge, but not an ordinary edge the user drew to the group node (CYTOSCAPE-13148)
		CyEdge existing = getMetaEdge(node, groupNode);
		if (existing != null)
			return existing;

		if (isIncoming(edge)) {
			metaEdge = rootNetwork.addEdge(node, groupNode, edge.isDirected());
			source = node;
			target = groupNode;
		} else {
			metaEdge = rootNetwork.addEdge(groupNode, node, edge.isDirected());
			source = groupNode;
			target = node;
		}

		nameMetaEdge(metaEdge, source, target);
		createIfNecessary(metaEdge, CyNetwork.HIDDEN_ATTRS, ISMETA_EDGE_ATTR, Boolean.class);
		rootNetwork.getRow(metaEdge, CyNetwork.HIDDEN_ATTRS).set(ISMETA_EDGE_ATTR, Boolean.TRUE);

		// System.out.println("Created metaEdge "+metaEdge.getSUID()+": "+metaEdge+" edge count = "+rootNetwork.getEdgeCount());
		return metaEdge;
	}

	private void addPartnerMetaEdges(CyNetwork net, CyEdge connectingEdge, 
									                 CyGroup partnerGroup, CyEdge metaEdge) {
		// System.out.println("Group "+this.toString()+" adding meta edges for parter "+partnerGroup.getGroupNode().toString());

		// Are we partners in this network?
		if (!partnerGroup.getNetworkSet().contains(net))
			return;

		CyEdge metaMetaEdge = null;
		CyGroupImpl partner = (CyGroupImpl)partnerGroup;
		// System.out.println("Creating partner meta edge");
		metaMetaEdge = createMetaEdge(connectingEdge, partnerGroup.getGroupNode(), this.groupNode);

		if (metaMetaEdge != null) {
			partner.addMetaEdge(metaEdge, metaMetaEdge);
			addMetaEdge(metaEdge, metaMetaEdge);
		}
		partner.addMetaEdge(connectingEdge, metaEdge);

		// Now, get our partner's metaEdges and add any that point to our children
		// XXX Performance hog XXX
		for (CyEdge outerEdge: partner.getMetaEdges(connectingEdge)) {
			addMetaEdge(connectingEdge, outerEdge);
		}
		// partner.printGroup();
	}

	public boolean isMeta(CyEdge edge) {
		Boolean meta = rootNetwork.getRow(edge, CyNetwork.HIDDEN_ATTRS).
								get(ISMETA_EDGE_ATTR, Boolean.class, Boolean.FALSE);

		return meta.booleanValue();
	}

	public boolean isConnectingEdge(CyEdge edge) {
		CyNode source = edge.getSource();
		CyNode target = edge.getTarget();
		if (getGroupNetwork().containsNode(source) || getGroupNetwork().containsNode(target))
			return true;
		return false;
	}

	public boolean isIncoming(CyEdge edge) {
		CyNode target = edge.getTarget();
		if (target.equals(groupNode) || getGroupNetwork().containsNode(target))
			return true;
		return false;
	}

	protected CyNode getPartner(CyEdge edge) {
		CyNode source = edge.getSource();
		CyNode target = edge.getTarget();
		if (source.equals(groupNode) || getGroupNetwork().containsNode(source))
			return target;
		return source;
	}

	private void createIfNecessary(CyIdentifiable entry, String tableName, 
								   String attribute, Class<?> type) {
		CyTable table = rootNetwork.getRow(entry, tableName).getTable();
		if (table.getColumn(attribute) == null)
			table.createColumn(attribute, type, false);

		return;
	}

	public void updateCountAttributes(CyNetwork net) {
		CyTable nodeTable = net.getDefaultNodeTable();
		CyColumn childrenColumn = nodeTable.getColumn(CHILDREN_ATTR);
		if (childrenColumn == null) {
			nodeTable.createColumn(CHILDREN_ATTR, Integer.class, true);
		}

		if (!nodeTable.rowExists(groupNode.getSUID())) {
			// Shouldn't happen!
			return;
		}
		CyRow groupRow = nodeTable.getRow(groupNode.getSUID());

		// Fix up the NAME
		if (neverCollapsed) {
			groupRow.set(CyNetwork.NAME, groupRow.get(CyRootNetwork.SHARED_NAME, String.class));
			neverCollapsed = false;
		}

		groupRow.set(CHILDREN_ATTR, getGroupNetwork().getNodeCount());

		CyColumn descendentsColumn = nodeTable.getColumn(DESCENDENTS_ATTR);
		if (descendentsColumn == null) {
			nodeTable.createColumn(DESCENDENTS_ATTR, Integer.class, true);
		}

		int nDescendents = getGroupNetwork().getNodeCount();
		for (CyNode node: getGroupNetwork().getNodeList()) {
			if (mgr.isGroup(node, rootNetwork)) {
				Integer d = nodeTable.getRow(node.getSUID()).get(DESCENDENTS_ATTR, Integer.class);
				if (d != null)
					nDescendents += d.intValue();
			}
		}
		groupRow.set(DESCENDENTS_ATTR, nDescendents);
	}

	public boolean metaAlreadyExists(CyNode source, CyNode target) {
		List<CyEdge> edges = rootNetwork.getConnectingEdgeList(source, target, CyEdge.Type.ANY);
		for (CyEdge groupEdge: edges) {
			if (isMeta(groupEdge)) {
				return true;
			}
		}
		return false;
	}

	private CyEdge getMetaEdge(CyNode source, CyNode target) {
		List<CyEdge> edges = rootNetwork.getConnectingEdgeList(source, target, CyEdge.Type.ANY);
		for (CyEdge groupEdge: edges) {
			if (isMeta(groupEdge)) {
				return groupEdge;
			}
		}
		return null;
	}

	public boolean isCollapsing() { return collapsing; }
	public boolean isExpanding() { return expanding; }

	// We need this to determine if the group node has ever been
	// shown.  The first time it's shown, we need to add the name
	// in the NAME column;
	public boolean neverCollapsed() { return neverCollapsed; }

	private void saveLocalAttributes(CyNetwork net, CyIdentifiable cyObject) {
		CyRow localRow = net.getRow(cyObject, CyNetwork.LOCAL_ATTRS);
		Long netSuid = net.getSUID();
		if (!savedLocalValuesMap.containsKey(net.getSUID()))
			savedLocalValuesMap.put(netSuid, new HashMap<CyIdentifiable, Map<String, Object>>());
		savedLocalValuesMap.get(netSuid).put(cyObject, new HashMap<String, Object>(localRow.getAllValues()));
		CyRow hiddenRow = net.getRow(cyObject, CyNetwork.HIDDEN_ATTRS);
		if (!savedHiddenValuesMap.containsKey(net.getSUID()))
			savedHiddenValuesMap.put(netSuid, new HashMap<CyIdentifiable, Map<String, Object>>());
		savedHiddenValuesMap.get(netSuid).put(cyObject, new HashMap<String, Object>(hiddenRow.getAllValues()));
	}

	private void restoreLocalAttributes(CyNetwork net, Set<CyIdentifiable> cyObjects) {
		Long netSuid = net.getSUID();
		for (CyIdentifiable cyObject: cyObjects) {
			if (savedLocalValuesMap.containsKey(netSuid) &&
			    savedLocalValuesMap.get(netSuid).containsKey(cyObject)) {
				copyAttributes(net, cyObject, savedLocalValuesMap.get(netSuid).get(cyObject),
				               net.getRow(cyObject, CyNetwork.LOCAL_ATTRS));
			}

			if (savedHiddenValuesMap.containsKey(cyObject) &&
			    savedHiddenValuesMap.get(netSuid).containsKey(cyObject)) {
				copyAttributes(net, cyObject, savedHiddenValuesMap.get(netSuid).get(cyObject),
				               net.getRow(cyObject, CyNetwork.HIDDEN_ATTRS));
			}
		}
	}

	private void copyAttributes(CyNetwork net, CyIdentifiable object, Map<String, Object> values, CyRow row) {
		CyTable table = row.getTable();
		for (CyColumn column: table.getColumns()) {
			// if (column.getVirtualColumnInfo().isVirtual() || 
			//     column.getVirtualColumnInfo().isImmutable())
			// 	continue;
			if (column.getVirtualColumnInfo().isVirtual())
				continue;

			if (values.containsKey(column.getName())) {
				row.set(column.getName(), values.get(column.getName()));
			}
		}
	}

	private void copyEdgeName(CyNetwork net, CyEdge edge) {
		String localName = net.getRow(edge).get(CyNetwork.NAME, String.class);
		if (localName == null || localName.length() == 0) {
			net.getRow(edge).set(CyNetwork.NAME, 
			                     rootNetwork.getRow(edge).get(CyRootNetwork.SHARED_NAME, String.class));
		}
		String localInteraction = net.getRow(edge).get(CyEdge.INTERACTION, String.class);
		if (localInteraction == null || localInteraction.length() == 0) {
			net.getRow(edge).set(CyEdge.INTERACTION, 
			                     rootNetwork.getRow(edge).get(CyRootNetwork.SHARED_INTERACTION, String.class));
		}
	}

	private void nameMetaEdge(CyEdge edge, CyNode source, CyNode target) {
		// Add the name and mark this as a meta-edge
		String sourceName = rootNetwork.getRow(source).get(CyRootNetwork.SHARED_NAME, String.class);
		String targetName = rootNetwork.getRow(target).get(CyRootNetwork.SHARED_NAME, String.class);

		if (sourceName == null || targetName == null) return;

		// Already done?
		if (rootNetwork.getRow(edge).get(CyRootNetwork.SHARED_NAME, String.class) != null)
			return;

		rootNetwork.getRow(edge).set(CyRootNetwork.SHARED_NAME, sourceName+" (meta) "+targetName);
		rootNetwork.getRow(edge).set(CyRootNetwork.SHARED_INTERACTION, "meta");
	}

	protected void printGroup() {
		System.out.println("Group "+this);
		System.out.println("Nodes:");
		for (CyNode n: getNodeList()) {
			System.out.println("	"+n);
		}
		System.out.println("Networks:");
		for (CyNetwork n: networkSet) {
			System.out.println("	"+n);
		}
		System.out.println("Internal edges:");
		for (CyEdge edge: getInternalEdgeList()) {
			System.out.println("	 SUID: "+edge.getSUID()+": "+edge);
		}
		System.out.println("External edges:");
		for (CyEdge edge: getExternalEdgeList()) {
			System.out.println("	 SUID: "+edge.getSUID()+": "+edge);
		}
		System.out.println("Meta edges:");
		for (CyEdge edge: getMetaEdgeList()) {
			System.out.println("	 SUID: "+edge.getSUID()+": "+edge);
		}
		System.out.println("Member edges:");
		for (CyEdge edge: memberEdges) {
			System.out.println("	 SUID: "+edge.getSUID()+": "+edge);
		}
	}
}
