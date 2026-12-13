package org.cytoscape.view.model.internal.network.spacial;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import org.cytoscape.model.CyEdge;
import org.cytoscape.model.CyNode;
import org.cytoscape.view.model.SnapshotEdgeInfo;
import org.cytoscape.view.model.View;
import org.cytoscape.view.model.internal.network.snapshot.CyNetworkViewSnapshotImpl;
import org.cytoscape.view.model.internal.network.snapshot.CyNodeViewSnapshotImpl;
import org.cytoscape.view.model.spacial.EdgeSpacialIndex2DEnumerator;
import org.cytoscape.view.model.spacial.NetworkSpacialIndex2D;
import org.cytoscape.view.model.spacial.NodeSpacialIndex2DEnumerator;
import org.cytoscape.view.model.spacial.SpacialIndex2DEnumerator;

public class SimpleSpacialIndex2DSnapshotImpl implements NetworkSpacialIndex2D {

	private final CyNetworkViewSnapshotImpl snapshot;
	
	// The snapshot is immutable so we can cache whatever we want
	private double[] mbrd = null;
	private float[]  mbrf = null;
	
	private QueryResults cachedQueryResults;
	
	
	public SimpleSpacialIndex2DSnapshotImpl(CyNetworkViewSnapshotImpl snapshot) {
		this.snapshot = snapshot;
	}
	
	
	/** An item paired with its z value, so the z value is looked up once per item rather than once per comparison. */
	private record ZEntry<T>(double z, T item) { }
	
	private static final Comparator<ZEntry<?>> Z_ORDER = (a, b) -> Double.compare(a.z, b.z);
	
	/** An edge together with its endpoint node views, resolved once per query instead of on every render pass. */
	private record EdgeEntry(View<CyEdge> edge, CyNodeViewSnapshotImpl source, CyNodeViewSnapshotImpl target) { }
	
	
	/**
	 * Stable sort by z, same order as Collections.sort with a z comparator.
	 * Skips sorting entirely when every item has the same z (the common case), since a stable sort would not change the order.
	 */
	private static <T> List<T> sortByZ(List<T> items, java.util.function.ToDoubleFunction<T> zFunction) {
		int n = items.size();
		if(n < 2)
			return items;
		
		double[] z = new double[n];
		boolean sameZ = true;
		for(int i = 0; i < n; i++) {
			z[i] = zFunction.applyAsDouble(items.get(i));
			if(sameZ && Double.compare(z[i], z[0]) != 0)
				sameZ = false;
		}
		if(sameZ)
			return items;
		
		@SuppressWarnings("unchecked")
		ZEntry<T>[] entries = new ZEntry[n];
		for(int i = 0; i < n; i++)
			entries[i] = new ZEntry<>(z[i], items.get(i));
		Arrays.sort(entries, Z_ORDER); // stable
		
		List<T> sorted = new ArrayList<>(n);
		for(var entry : entries)
			sorted.add(entry.item);
		return sorted;
	}
	

	@Override
	public void getMBR(float[] extents) {
		initMBR();
		if(extents != null) {
			extents[X_MIN] = mbrf[X_MIN];
			extents[Y_MIN] = mbrf[Y_MIN];
			extents[X_MAX] = mbrf[X_MAX];
			extents[Y_MAX] = mbrf[Y_MAX];
		}
	}

	@Override
	public void getMBR(double[] extents) {
		initMBR();
		if(extents != null) {
			extents[X_MIN] = mbrd[X_MIN];
			extents[Y_MIN] = mbrd[Y_MIN];
			extents[X_MAX] = mbrd[X_MAX];
			extents[Y_MAX] = mbrd[Y_MAX];
		}
	}
	

	private void initMBR() {
		if(mbrd == null || mbrf == null) {
			Iterator<CyNodeViewSnapshotImpl> iter = snapshot.getSnapshotNodeViews().iterator();
			if(!iter.hasNext()) {
				mbrd = new double[4];
				mbrf = new float[4];
			} else {
				CyNodeViewSnapshotImpl node = iter.next();
				double x = node.x;
				double y = node.y;
				double h = node.h;
				double w = node.w;
				
				double xMin = x - (w/2);
				double xMax = x + (w/2);
				double yMin = y - (h/2);
				double yMax = y + (h/2);
				
				while(iter.hasNext()) {
					node = iter.next();
					x = node.x;
					y = node.y;
					h = node.h;
					w = node.w;
					
					xMin = Math.min(xMin, x - (w/2));
					xMax = Math.max(xMax, x + (w/2));
					yMin = Math.min(yMin, y - (h/2));
					yMax = Math.max(yMax, y + (h/2));
				}
				
				mbrd = new double[4];
				mbrd[X_MIN] = xMin;
				mbrd[X_MAX] = xMax;
				mbrd[Y_MIN] = yMin;
				mbrd[Y_MAX] = yMax;
				
				mbrf = new float[4];
				mbrf[X_MIN] = (float) xMin;
				mbrf[X_MAX] = (float) xMax;
				mbrf[Y_MIN] = (float) yMin;
				mbrf[Y_MAX] = (float) yMax;
			}
		}
	}
	
	@Override
	public boolean exists(Long suid) {
		return snapshot.getNodeView(suid) != null;
	}

	@Override
	public boolean get(Long suid, float[] extents) {
		var node = snapshot.getNodeView(suid);
		if(node == null)
			return false;
		copyExtents(node, extents);
		return true;
	}

	@Override
	public boolean get(Long suid, double[] extents) {
		var node = snapshot.getNodeView(suid);
		if(node == null)
			return false;
		copyExtents(node, extents);
		return true;
	}

	private static void copyExtents(CyNodeViewSnapshotImpl node, float[] extents) {
		if(extents != null) {
			double x = node.x;
			double y = node.y;
			double h = node.h;
			double w = node.w;
			extents[X_MIN] = (float) (x - (w/2));
			extents[X_MAX] = (float) (x + (w/2));
			extents[Y_MIN] = (float) (y - (h/2));
			extents[Y_MAX] = (float) (y + (h/2));
		}
	}
	
	private static void copyExtents(CyNodeViewSnapshotImpl node, double[] extents) {
		if(extents != null) {
			double x = node.x;
			double y = node.y;
			double h = node.h;
			double w = node.w;
			extents[X_MIN] = x - (w/2);
			extents[X_MAX] = x + (w/2);
			extents[Y_MIN] = y - (h/2);
			extents[Y_MAX] = y + (h/2);
		}
	}
	
	@Override
	public int size() {
		return snapshot.getNodeCount();
	}

	private QueryResults computeQueryOverlap(float xMin, float yMin, float xMax, float yMax, BooleanSupplier isCancelled) {
		initMBR();
		
		// Snap to MBR, if user zooms way out we can use cached MBR results.
		xMin = Math.max(xMin, mbrf[X_MIN]);
		yMin = Math.max(yMin, mbrf[Y_MIN]);
		xMax = Math.min(xMax, mbrf[X_MAX]);
		yMax = Math.min(yMax, mbrf[Y_MAX]);
		
		// This method is not synchronized, get a reference before doing the test just in case the reference changes
		var cache = cachedQueryResults;
		if(cache != null && cache.matches(xMin,yMin,xMax,yMax)) {
			return cache;
		}
		
		List<CyNodeViewSnapshotImpl> overlapNodes = new ArrayList<>();
		for(var node : snapshot.getSnapshotNodeViews()) {
			if(isCancelled != null && isCancelled.getAsBoolean()) {
				return null;
			}
			
			double x = node.x;
			double y = node.y;
			double h = node.h;
			double w = node.w;
			double aMin = x - (w/2);
			double aMax = x + (w/2);
			double bMin = y - (h/2);
			double bMax = y + (h/2);
			
			if(intersects(xMin,yMin,xMax,yMax,  aMin,bMin,aMax,bMax)) {
				overlapNodes.add(node);
			}
		}
		
		overlapNodes = sortByZ(overlapNodes, node -> snapshot.getNodeZ(node.getSUID()));
		cachedQueryResults = new QueryResults(xMin, yMin, xMax, yMax, overlapNodes);
		return cachedQueryResults;
	}
	
	@Override
	public SpacialIndex2DEnumerator<Long> queryAll() {
		initMBR();
		return queryOverlap(mbrf[X_MIN], mbrf[Y_MIN], mbrf[X_MAX], mbrf[Y_MAX]);
	}
	
	@Override
	public SpacialIndex2DEnumerator<Long> queryOverlap(float xMin, float yMin, float xMax, float yMax) {
		QueryResults cache = computeQueryOverlap(xMin, yMin, xMax, yMax, null);
		return new SimpleNodeEnumerator(cache.getOverlapNodes());
	}
	
	@Override
	public NodeSpacialIndex2DEnumerator queryAllNodes(BooleanSupplier isCancelled) {
		initMBR();
		return queryOverlapNodes(mbrf[X_MIN], mbrf[Y_MIN], mbrf[X_MAX], mbrf[Y_MAX], isCancelled);
	}
	
	@Override
	public NodeSpacialIndex2DEnumerator queryOverlapNodes(float xMin, float yMin, float xMax, float yMax, BooleanSupplier isCancelled) {
		QueryResults cache = computeQueryOverlap(xMin, yMin, xMax, yMax, isCancelled);
		if(cache == null)
			return null;
		return new SimpleNodeEnumerator(cache.getOverlapNodes());
	}
	
	public EdgeSpacialIndex2DEnumerator queryAllEdges(BooleanSupplier isCancelled) {
		initMBR();
		return queryOverlapEdges(mbrf[X_MIN], mbrf[Y_MIN], mbrf[X_MAX], mbrf[Y_MAX], isCancelled);
	}
	
	
	public EdgeSpacialIndex2DEnumerator queryOverlapEdges(float xMin, float yMin, float xMax, float yMax, BooleanSupplier isCancelled) {
		QueryResults cache = computeQueryOverlap(xMin, yMin, xMax, yMax, isCancelled);
		if(cache == null)
			return null;
		var adjacentEdges = cache.getAdjacentEdges(isCancelled);
		if(adjacentEdges == null)
			return null;
		return new SimpleEdgeEnumerator(adjacentEdges);
	}
	

	private static boolean intersects(float x1, float y1, float x2, float y2, 
			double a1, double b1, double a2, double b2) {
		return x1 <= a2 && a1 <= x2 && y1 <= b2 && b1 <= y2;
	}
	
	
	private class QueryResults {
		
		private final float xMin;
		private final float yMin;
		private final float xMax;
		private final float yMax;
		private final List<CyNodeViewSnapshotImpl> overlapNodes;
		private List<EdgeEntry> edges;
		
		QueryResults(float xMin, float yMin, float xMax, float yMax, List<CyNodeViewSnapshotImpl> overlapNodes) {
			this.xMin = xMin;
			this.yMin = yMin;
			this.xMax = xMax;
			this.yMax = yMax;
			this.overlapNodes = overlapNodes;
		}
		
		boolean matches(float xMin, float yMin, float xMax, float yMax) {
			return this.xMin == xMin && this.yMin == yMin && this.xMax == xMax && this.yMax == yMax;
		}
		
		List<CyNodeViewSnapshotImpl> getOverlapNodes() {
			return overlapNodes;
		}
		
		synchronized List<EdgeEntry> getAdjacentEdges(BooleanSupplier isCancelled) {
			if(edges == null) {
				List<EdgeEntry> tempEdges = new ArrayList<>();
				
				// Position of each node in overlapNodes. An edge is collected from whichever of its endpoints
				// comes first, so it is added once; one lookup both decides that and finds the other endpoint.
				int n = overlapNodes.size();
				Map<Long,Integer> positions = new HashMap<>(Math.max(16, (int)(n / 0.75f) + 1));
				for(int i = 0; i < n; i++) {
					positions.put(overlapNodes.get(i).getSUID(), i);
				}
				
				for(int i = 0; i < n; i++) {
					if(isCancelled != null && isCancelled.getAsBoolean()) {
						return null;
					}
					
					var node = overlapNodes.get(i);
					long nodeSuid = node.getSUID();
					Iterable<View<CyEdge>> touchingEdges = snapshot.getAdjacentEdgeIterable(nodeSuid);
					for(View<CyEdge> edge : touchingEdges) {
						SnapshotEdgeInfo edgeInfo = snapshot.getEdgeInfo(edge);
						long sourceSuid = edgeInfo.getSourceViewSUID();
						long targetSuid = edgeInfo.getTargetViewSUID();
						long otherSuid = nodeSuid ^ sourceSuid ^ targetSuid;
						
						CyNodeViewSnapshotImpl other;
						Integer otherPos = positions.get(otherSuid);
						if(otherPos == null) {
							other = snapshot.getNodeView(otherSuid); // endpoint outside the query area
						} else if(otherPos < i) {
							continue; // already collected from the other endpoint
						} else {
							other = overlapNodes.get(otherPos);
						}
						
						var source = sourceSuid == nodeSuid ? node : other;
						var target = targetSuid == nodeSuid ? node : other;
						tempEdges.add(new EdgeEntry(edge, source, target));
					}
				}
				
				if(snapshot.hasEdgeZ()) {
					tempEdges = sortByZ(tempEdges, entry -> snapshot.getEdgeZ(entry.edge.getSUID()));
				}
				
				edges = tempEdges;
			}
			return edges;
		}
	}

	
	private class SimpleNodeEnumerator implements NodeSpacialIndex2DEnumerator {

		private final int size;
		private final Iterator<CyNodeViewSnapshotImpl> iter;
		
		public SimpleNodeEnumerator(List<CyNodeViewSnapshotImpl> nodes) {
			this.size = nodes.size();
			this.iter = nodes.iterator();
		}
		
		@Override
		public int size() {
			return size;
		}

		@Override
		public boolean hasNext() {
			return iter.hasNext();
		}

		@Override
		public Long nextExtents(float[] extents) {
			var node = iter.next();
			copyExtents(node, extents);
			return node.getSUID();
		}

		@Override
		public View<CyNode> nextNode() {
			return iter.next();
		}

		@Override
		public View<CyNode> nextNodeExtents(float[] extents) {
			var node = iter.next();
			copyExtents(node, extents);
			return node;
		}
	}
	
	
	private class SimpleEdgeEnumerator implements EdgeSpacialIndex2DEnumerator {

		private final int size;
		private final Iterator<EdgeEntry> iter;
		
		public SimpleEdgeEnumerator(List<EdgeEntry> edges) {
			this.size = edges.size();
			this.iter = edges.iterator();
		}
		
		@Override
		public int size() {
			return size;
		}

		@Override
		public boolean hasNext() {
			return iter.hasNext();
		}

		@Override
		public View<CyEdge> nextEdge() {
			return iter.next().edge;
		}
		
		@Override
		public View<CyEdge> nextEdgeWithNodeExtents(float[] sourceExtents, float[] targetExtents, View<CyNode>[] nodes) {
			var entry = iter.next();
			copyExtents(entry.source, sourceExtents);
			copyExtents(entry.target, targetExtents);
			if(nodes != null && nodes.length >= 2) {
				nodes[0] = entry.source;
				nodes[1] = entry.target;
			}
			return entry.edge;
		}
	}

}
