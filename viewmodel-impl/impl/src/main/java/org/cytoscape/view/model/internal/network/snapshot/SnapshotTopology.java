package org.cytoscape.view.model.internal.network.snapshot;

import java.util.Arrays;

import org.cytoscape.view.model.internal.network.CyEdgeViewImpl;
import org.cytoscape.view.model.internal.network.CyNodeViewImpl;

import io.vavr.collection.HashSet;
import io.vavr.collection.Map;
import io.vavr.collection.Set;

/**
 * The nodes and edges of a network view, and which edges touch each node, in arrays.
 * <p>
 * Built from the view's persistent maps, which are replaced whenever a node or edge is added or removed. So a
 * topology built from the same map objects is still correct, and is shared by every snapshot taken until the next
 * such change. Nodes, edges and each node's edges are in the iteration order of those maps, the order snapshots
 * have always returned them in.
 */
final class SnapshotTopology {

	private final Map<Long,CyNodeViewImpl> viewSuidToNode;
	private final Map<Long,CyEdgeViewImpl> viewSuidToEdge;
	private final Map<Long,Set<CyEdgeViewImpl>> adjacentEdgeMap;

	final CyNodeViewImpl[] nodes;
	final LongIntHashMap nodeIndex; // node view SUID -> position in nodes
	final CyEdgeViewImpl[] edges;
	final LongIntHashMap edgeIndex; // edge view SUID -> position in edges
	final int[] edgeSource; // position of each edge's source node
	final int[] edgeTarget; // position of each edge's target node

	// The edges touching node i are adjEdge[adjStart[i]] .. adjEdge[adjStart[i+1] - 1], with the position of
	// the node at their other end in adjOther (the node itself for a self loop).
	final int[] adjStart;
	final int[] adjEdge;
	final int[] adjOther;

	private SnapshotTopology(Map<Long,CyNodeViewImpl> viewSuidToNode, Map<Long,CyEdgeViewImpl> viewSuidToEdge,
			Map<Long,Set<CyEdgeViewImpl>> adjacentEdgeMap) {
		this.viewSuidToNode = viewSuidToNode;
		this.viewSuidToEdge = viewSuidToEdge;
		this.adjacentEdgeMap = adjacentEdgeMap;

		int n = viewSuidToNode.size();
		nodes = new CyNodeViewImpl[n];
		nodeIndex = new LongIntHashMap(n);
		int i = 0;
		for (CyNodeViewImpl node : viewSuidToNode.values()) {
			nodes[i] = node;
			nodeIndex.put(node.getSUID(), i);
			i++;
		}

		int m = viewSuidToEdge.size();
		edges = new CyEdgeViewImpl[m];
		edgeIndex = new LongIntHashMap(m);
		edgeSource = new int[m];
		edgeTarget = new int[m];
		int e = 0;
		for (CyEdgeViewImpl edge : viewSuidToEdge.values()) {
			edges[e] = edge;
			edgeIndex.put(edge.getSUID(), e);
			edgeSource[e] = nodeIndex.get(edge.getSourceSuid());
			edgeTarget[e] = nodeIndex.get(edge.getTargetSuid());
			e++;
		}

		adjStart = new int[n + 1];
		int[] adjE = new int[Math.max(16, 2 * m)];
		int[] adjO = new int[adjE.length];
		int k = 0;
		for (i = 0; i < n; i++) {
			adjStart[i] = k;
			long nodeSuid = nodes[i].getSUID();
			for (CyEdgeViewImpl edge : adjacentEdgeMap.getOrElse(nodeSuid, HashSet.empty())) {
				int edgePos = edgeIndex.get(edge.getSUID());
				if (edgePos < 0)
					continue; // can't happen: the maps are changed together under the edge lock
				if (k == adjE.length) {
					adjE = Arrays.copyOf(adjE, k * 2);
					adjO = Arrays.copyOf(adjO, k * 2);
				}
				long otherSuid = nodeSuid ^ edge.getSourceSuid() ^ edge.getTargetSuid();
				adjE[k] = edgePos;
				adjO[k] = nodeIndex.get(otherSuid);
				k++;
			}
		}
		adjStart[n] = k;
		adjEdge = adjE;
		adjOther = adjO;
	}

	/** Returns this topology if it was built from these maps, otherwise builds a new one. */
	static SnapshotTopology get(SnapshotTopology cached, Map<Long,CyNodeViewImpl> viewSuidToNode,
			Map<Long,CyEdgeViewImpl> viewSuidToEdge, Map<Long,Set<CyEdgeViewImpl>> adjacentEdgeMap) {
		if (cached != null && cached.viewSuidToNode == viewSuidToNode && cached.viewSuidToEdge == viewSuidToEdge
				&& cached.adjacentEdgeMap == adjacentEdgeMap)
			return cached;
		return new SnapshotTopology(viewSuidToNode, viewSuidToEdge, adjacentEdgeMap);
	}

	int nodeCount() {
		return nodes.length;
	}

	int edgeCount() {
		return edges.length;
	}
}
