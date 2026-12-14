package org.cytoscape.view.model.internal.network.snapshot;

import java.util.Arrays;
import java.util.function.BooleanSupplier;

import org.cytoscape.model.CyEdge;
import org.cytoscape.model.CyNode;
import org.cytoscape.view.model.View;
import org.cytoscape.view.model.spacial.EdgeSpacialIndex2DEnumerator;
import org.cytoscape.view.model.spacial.NetworkSpacialIndex2D;
import org.cytoscape.view.model.spacial.NodeSpacialIndex2DEnumerator;
import org.cytoscape.view.model.spacial.SpacialIndex2DEnumerator;

/**
 * Spatial queries over a snapshot's {@link SnapshotGeometry}: nodes are found by scanning arrays of positions
 * and sizes, and their edges from the topology's adjacency arrays. Results are in the order the views have always
 * come in: the snapshot's node order, stably sorted by z when z values differ.
 */
public class SnapshotSpacialIndex2D implements NetworkSpacialIndex2D {

	private static final int CANCEL_CHECK_INTERVAL = 1024;

	private final CyNetworkViewSnapshotImpl snapshot;

	// The snapshot is immutable, so the last query's results stay valid for a repeat of the same query.
	private volatile QueryResults cachedQueryResults;

	public SnapshotSpacialIndex2D(CyNetworkViewSnapshotImpl snapshot) {
		this.snapshot = snapshot;
	}

	private SnapshotGeometry geometry() {
		return snapshot.geometry();
	}

	@Override
	public void getMBR(float[] extents) {
		if (extents != null) {
			double[] mbr = geometry().mbr;
			extents[X_MIN] = (float) mbr[X_MIN];
			extents[Y_MIN] = (float) mbr[Y_MIN];
			extents[X_MAX] = (float) mbr[X_MAX];
			extents[Y_MAX] = (float) mbr[Y_MAX];
		}
	}

	@Override
	public void getMBR(double[] extents) {
		if (extents != null) {
			double[] mbr = geometry().mbr;
			extents[X_MIN] = mbr[X_MIN];
			extents[Y_MIN] = mbr[Y_MIN];
			extents[X_MAX] = mbr[X_MAX];
			extents[Y_MAX] = mbr[Y_MAX];
		}
	}

	/** Position of a visible node, or -1. */
	private int visiblePosition(Long suid) {
		if (suid == null)
			return -1;
		var g = geometry();
		int pos = g.topology.nodeIndex.get(suid);
		return pos >= 0 && g.isVisible(pos) ? pos : -1;
	}

	@Override
	public boolean exists(Long suid) {
		return visiblePosition(suid) >= 0;
	}

	@Override
	public boolean get(Long suid, float[] extents) {
		int pos = visiblePosition(suid);
		if (pos < 0)
			return false;
		copyExtents(geometry(), pos, extents);
		return true;
	}

	@Override
	public boolean get(Long suid, double[] extents) {
		int pos = visiblePosition(suid);
		if (pos < 0)
			return false;
		copyExtents(geometry(), pos, extents);
		return true;
	}

	private static void copyExtents(SnapshotGeometry g, int pos, float[] extents) {
		if (extents != null) {
			double x = g.x[pos], y = g.y[pos], w = g.w[pos], h = g.h[pos];
			extents[X_MIN] = (float) (x - (w / 2));
			extents[X_MAX] = (float) (x + (w / 2));
			extents[Y_MIN] = (float) (y - (h / 2));
			extents[Y_MAX] = (float) (y + (h / 2));
		}
	}

	private static void copyExtents(SnapshotGeometry g, int pos, double[] extents) {
		if (extents != null) {
			double x = g.x[pos], y = g.y[pos], w = g.w[pos], h = g.h[pos];
			extents[X_MIN] = x - (w / 2);
			extents[X_MAX] = x + (w / 2);
			extents[Y_MIN] = y - (h / 2);
			extents[Y_MAX] = y + (h / 2);
		}
	}

	@Override
	public int size() {
		return snapshot.getNodeCount();
	}

	private static boolean isCancelled(BooleanSupplier isCancelled) {
		return isCancelled != null && isCancelled.getAsBoolean();
	}

	private QueryResults computeQueryOverlap(float xMin, float yMin, float xMax, float yMax, BooleanSupplier isCancelled) {
		var g = geometry();
		double[] mbr = g.mbr;

		// Snap to the MBR, so every query that covers the whole network matches the cached results.
		xMin = Math.max(xMin, (float) mbr[X_MIN]);
		yMin = Math.max(yMin, (float) mbr[Y_MIN]);
		xMax = Math.min(xMax, (float) mbr[X_MAX]);
		yMax = Math.min(yMax, (float) mbr[Y_MAX]);

		var cache = cachedQueryResults;
		if (cache != null && cache.matches(xMin, yMin, xMax, yMax))
			return cache;

		double[] xs = g.x, ys = g.y, ws = g.w, hs = g.h;
		int n = xs.length;
		int[] found = new int[Math.min(n, 1024)];
		int count = 0;
		for (int i = 0; i < n; i++) {
			if ((i & (CANCEL_CHECK_INTERVAL - 1)) == 0 && isCancelled(isCancelled))
				return null;
			if (!g.isVisible(i))
				continue;
			double hw = ws[i] / 2, hh = hs[i] / 2;
			double x = xs[i], y = ys[i];
			if (xMin <= x + hw && x - hw <= xMax && yMin <= y + hh && y - hh <= yMax) {
				if (count == found.length)
					found = Arrays.copyOf(found, count * 2);
				found[count++] = i;
			}
		}
		found = Arrays.copyOf(found, count);
		if (!g.sameZ)
			sortByZ(found, g.z);

		var results = new QueryResults(xMin, yMin, xMax, yMax, found);
		cachedQueryResults = results;
		return results;
	}

	/** Stable sort of the positions by their z values; leaves them alone when every z is the same. */
	private static void sortByZ(int[] positions, double[] z) {
		int n = positions.length;
		if (n < 2)
			return;
		boolean same = true;
		double z0 = z[positions[0]];
		for (int i = 1; i < n && same; i++)
			same = Double.compare(z[positions[i]], z0) == 0;
		if (same)
			return;
		Integer[] boxed = new Integer[n];
		for (int i = 0; i < n; i++)
			boxed[i] = positions[i];
		Arrays.sort(boxed, (a, b) -> Double.compare(z[a], z[b])); // stable
		for (int i = 0; i < n; i++)
			positions[i] = boxed[i];
	}

	@Override
	public SpacialIndex2DEnumerator<Long> queryAll() {
		double[] mbr = geometry().mbr;
		return queryOverlap((float) mbr[X_MIN], (float) mbr[Y_MIN], (float) mbr[X_MAX], (float) mbr[Y_MAX]);
	}

	@Override
	public SpacialIndex2DEnumerator<Long> queryOverlap(float xMin, float yMin, float xMax, float yMax) {
		QueryResults results = computeQueryOverlap(xMin, yMin, xMax, yMax, null);
		return new NodeEnumerator(results.nodes);
	}

	@Override
	public NodeSpacialIndex2DEnumerator queryAllNodes(BooleanSupplier isCancelled) {
		double[] mbr = geometry().mbr;
		return queryOverlapNodes((float) mbr[X_MIN], (float) mbr[Y_MIN], (float) mbr[X_MAX], (float) mbr[Y_MAX], isCancelled);
	}

	@Override
	public NodeSpacialIndex2DEnumerator queryOverlapNodes(float xMin, float yMin, float xMax, float yMax, BooleanSupplier isCancelled) {
		QueryResults results = computeQueryOverlap(xMin, yMin, xMax, yMax, isCancelled);
		if (results == null)
			return null;
		return new NodeEnumerator(results.nodes);
	}

	@Override
	public EdgeSpacialIndex2DEnumerator queryAllEdges(BooleanSupplier isCancelled) {
		double[] mbr = geometry().mbr;
		return queryOverlapEdges((float) mbr[X_MIN], (float) mbr[Y_MIN], (float) mbr[X_MAX], (float) mbr[Y_MAX], isCancelled);
	}

	@Override
	public EdgeSpacialIndex2DEnumerator queryOverlapEdges(float xMin, float yMin, float xMax, float yMax, BooleanSupplier isCancelled) {
		QueryResults results = computeQueryOverlap(xMin, yMin, xMax, yMax, isCancelled);
		if (results == null)
			return null;
		int[] edges = results.getEdges(isCancelled);
		if (edges == null)
			return null;
		return new EdgeEnumerator(edges);
	}


	private class QueryResults {

		private final float xMin, yMin, xMax, yMax;
		/** Positions of the nodes found, in z order. */
		final int[] nodes;
		/** Positions of the edges touching those nodes, in z order. */
		private int[] edges;

		QueryResults(float xMin, float yMin, float xMax, float yMax, int[] nodes) {
			this.xMin = xMin;
			this.yMin = yMin;
			this.xMax = xMax;
			this.yMax = yMax;
			this.nodes = nodes;
		}

		boolean matches(float xMin, float yMin, float xMax, float yMax) {
			return this.xMin == xMin && this.yMin == yMin && this.xMax == xMax && this.yMax == yMax;
		}

		synchronized int[] getEdges(BooleanSupplier isCancelled) {
			if (edges != null)
				return edges;

			var g = geometry();
			var t = g.topology;
			int[] adjStart = t.adjStart, adjEdge = t.adjEdge, adjOther = t.adjOther;

			// 1 + the rank of each node in the results, 0 for nodes not found. An edge is collected from
			// whichever of its endpoints comes first, so it is added once.
			int[] rank = new int[t.nodeCount()];
			for (int i = 0; i < nodes.length; i++)
				rank[nodes[i]] = i + 1;

			int[] found = new int[Math.max(16, nodes.length * 2)];
			int count = 0;
			for (int i = 0; i < nodes.length; i++) {
				if ((i & (CANCEL_CHECK_INTERVAL - 1)) == 0 && isCancelled(isCancelled))
					return null;
				int node = nodes[i];
				for (int k = adjStart[node], end = adjStart[node + 1]; k < end; k++) {
					int otherRank = rank[adjOther[k]];
					if (otherRank != 0 && otherRank - 1 < i)
						continue; // already collected from the other endpoint
					int edge = adjEdge[k];
					if (!snapshot.isEdgeVisible(edge))
						continue;
					if (count == found.length)
						found = Arrays.copyOf(found, count * 2);
					found[count++] = edge;
				}
			}
			found = Arrays.copyOf(found, count);

			if (snapshot.hasEdgeZ()) {
				double[] z = new double[t.edgeCount()];
				for (int e : found)
					z[e] = snapshot.getEdgeZ(t.edges[e].getSUID());
				sortByZ(found, z);
			}

			edges = found;
			return edges;
		}
	}


	private class NodeEnumerator implements NodeSpacialIndex2DEnumerator {

		private final SnapshotGeometry g = geometry();
		private final int[] nodes;
		private int next;

		NodeEnumerator(int[] nodes) {
			this.nodes = nodes;
		}

		@Override
		public int size() {
			return nodes.length;
		}

		@Override
		public boolean hasNext() {
			return next < nodes.length;
		}

		@Override
		public Long nextExtents(float[] extents) {
			int pos = nodes[next++];
			copyExtents(g, pos, extents);
			return g.topology.nodes[pos].getSUID();
		}

		@Override
		public View<CyNode> nextNode() {
			return snapshot.getNodeViewAt(nodes[next++]);
		}

		@Override
		public View<CyNode> nextNodeExtents(float[] extents) {
			int pos = nodes[next++];
			copyExtents(g, pos, extents);
			return snapshot.getNodeViewAt(pos);
		}
	}


	private class EdgeEnumerator implements EdgeSpacialIndex2DEnumerator {

		private final SnapshotGeometry g = geometry();
		private final int[] edges;
		private int next;

		EdgeEnumerator(int[] edges) {
			this.edges = edges;
		}

		@Override
		public int size() {
			return edges.length;
		}

		@Override
		public boolean hasNext() {
			return next < edges.length;
		}

		@Override
		public View<CyEdge> nextEdge() {
			return snapshot.getEdgeViewAt(edges[next++]);
		}

		@Override
		public View<CyEdge> nextEdgeWithNodeExtents(float[] sourceExtents, float[] targetExtents, View<CyNode>[] nodes) {
			int edge = edges[next++];
			int source = g.topology.edgeSource[edge];
			int target = g.topology.edgeTarget[edge];
			copyExtents(g, source, sourceExtents);
			copyExtents(g, target, targetExtents);
			if (nodes != null && nodes.length >= 2) {
				nodes[0] = snapshot.getNodeViewAt(source);
				nodes[1] = snapshot.getNodeViewAt(target);
			}
			return snapshot.getEdgeViewAt(edge);
		}
	}
}
