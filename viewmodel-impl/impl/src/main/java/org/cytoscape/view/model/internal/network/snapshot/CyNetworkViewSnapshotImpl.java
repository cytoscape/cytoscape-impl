package org.cytoscape.view.model.internal.network.snapshot;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicReferenceArray;

import org.cytoscape.model.CyEdge;
import org.cytoscape.model.CyIdentifiable;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.view.model.CyNetworkViewSnapshot;
import org.cytoscape.view.model.SnapshotEdgeInfo;
import org.cytoscape.view.model.SnapshotNodeInfo;
import org.cytoscape.view.model.View;
import org.cytoscape.view.model.VisualLexicon;
import org.cytoscape.view.model.VisualProperty;
import org.cytoscape.view.model.internal.base.VPStore;
import org.cytoscape.view.model.internal.network.CyEdgeViewImpl;
import org.cytoscape.view.model.internal.network.CyNetworkViewImpl;
import org.cytoscape.view.model.internal.network.CyNodeViewImpl;
import org.cytoscape.view.model.internal.network.VPEdgeStore;
import org.cytoscape.view.model.internal.network.VPNetworkStore;
import org.cytoscape.view.model.internal.network.VPNodeStore;
import org.cytoscape.view.model.spacial.NetworkSpacialIndex2D;
import org.cytoscape.view.presentation.property.BasicVisualLexicon;

import io.vavr.collection.Map;
import io.vavr.collection.Set;

public class CyNetworkViewSnapshotImpl extends CyViewSnapshotBase<CyNetwork> implements CyNetworkViewSnapshot {
	
	private final String rendererId;
	private final CyNetworkViewImpl networkView;

	// View object is stored twice, using both the view suid and model suid as keys.
	private final Map<Long,CyNodeViewImpl> dataSuidToNode;
	private final Map<Long,CyNodeViewImpl> viewSuidToNode;
	private final Map<Long,CyEdgeViewImpl> dataSuidToEdge;
	private final Map<Long,CyEdgeViewImpl> viewSuidToEdge;
	
	// Key is SUID of View object
	private final Map<Long,Set<CyEdgeViewImpl>> adjacentEdgeMap;
	
	protected final VPNodeStore nodeVPs;
	protected final VPEdgeStore edgeVPs;
	protected final VPNetworkStore netVPs;
	
	private final NetworkSpacialIndex2D spacialIndex;
	private final boolean isBVL;
	
	private final boolean isNeverHidden;
	
	// Built on first use: the nodes, edges and node geometry in arrays (shared with other snapshots through the
	// view's cache when unchanged), and this snapshot's node and edge views, by position in those arrays.
	private final SnapshotCache cache;
	private final Object geometryLock = new Object();
	private volatile SnapshotGeometry geometry;
	private AtomicReferenceArray<CyNodeViewSnapshotImpl> snapshotNodeViews;
	private AtomicReferenceArray<CyEdgeViewSnapshotImpl> snapshotEdgeViews;
	
	public CyNetworkViewSnapshotImpl(
			CyNetworkViewImpl networkView,
			String rendererId,
			Map<Long,CyNodeViewImpl> dataSuidToNode,
			Map<Long,CyNodeViewImpl> viewSuidToNode,
			Map<Long,CyEdgeViewImpl> dataSuidToEdge,
			Map<Long,CyEdgeViewImpl> viewSuidToEdge,
			Map<Long,Set<CyEdgeViewImpl>> adjacentEdgeMap,
			VPNodeStore nodeVPs,
			VPEdgeStore edgeVPs,
			VPNetworkStore netVPs,
			VisualLexicon lexicon
	) {
		super(networkView.getSUID());
		this.networkView = networkView;
		this.rendererId = rendererId;
		this.viewSuidToNode = viewSuidToNode;
		this.dataSuidToNode = dataSuidToNode;
		this.viewSuidToEdge = viewSuidToEdge;
		this.dataSuidToEdge = dataSuidToEdge;
		this.adjacentEdgeMap = adjacentEdgeMap;
		this.nodeVPs = nodeVPs;
		this.edgeVPs = edgeVPs;
		this.netVPs = netVPs;
		this.isBVL = lexicon instanceof BasicVisualLexicon;
		this.isNeverHidden = networkView.isNeverHidden();
		this.cache = networkView.getSnapshotCache();
		
		this.spacialIndex = new SnapshotSpacialIndex2D(this);
	}
	
	SnapshotGeometry geometry() {
		var g = geometry;
		if(g == null) {
			synchronized(geometryLock) {
				g = geometry;
				if(g == null) {
					var topology = SnapshotTopology.get(cache.topology, viewSuidToNode, viewSuidToEdge, adjacentEdgeMap);
					cache.topology = topology;
					g = SnapshotGeometry.get(cache.geometry, topology, nodeVPs, isBVL, isNeverHidden);
					cache.geometry = g;
					snapshotNodeViews = new AtomicReferenceArray<>(topology.nodeCount());
					snapshotEdgeViews = new AtomicReferenceArray<>(topology.edgeCount());
					geometry = g; // published last, after the view arrays
				}
			}
		}
		return g;
	}
	
	@Override
	public VPStore getVPStore() {
		return netVPs;
	}
	
	public boolean isBVL() {
		return isBVL;
	}
	
	/** True if the edge at this position, and both its nodes, are visible. */
	boolean isEdgeVisible(int edgePos) {
		if(!isBVL || isNeverHidden)
			return true;
		var g = geometry();
		var t = g.topology;
		return t.edges[edgePos].isVisible() && g.isVisible(t.edgeSource[edgePos]) && g.isVisible(t.edgeTarget[edgePos]);
	}
	

	@Override
	protected <T> T getSpecialVisualProperty(Long suid, VisualProperty<T> vp) {
		if(getSUID().equals(suid)) {
			return netVPs.getSpecialVisualProperty(suid, vp);
		}
		return null;
	}
	
	/**
	 * Returns the view of the node at this position in the topology, or null if the node is not visible.
	 */
	CyNodeViewSnapshotImpl getNodeViewAt(int pos) {
		var g = geometry();
		if(!g.isVisible(pos))
			return null;
		var views = snapshotNodeViews;
		var view = views.get(pos);
		if(view == null) {
			view = new CyNodeViewSnapshotImpl(this, g.topology.nodes[pos], g.x[pos], g.y[pos], g.w[pos], g.h[pos]);
			var existing = views.compareAndExchange(pos, null, view);
			if(existing != null)
				view = existing; // another thread made it first; keep one view per node
		}
		return view;
	}
	
	/**
	 * Returns the view of the edge at this position in the topology, or null if it or one of its nodes is not visible.
	 */
	CyEdgeViewSnapshotImpl getEdgeViewAt(int pos) {
		return isEdgeVisible(pos) ? edgeViewAt(pos) : null;
	}
	
	/**
	 * Returns the view of the edge at this position without checking visibility, for edges a query already found
	 * visible. Edge visibility is read from the live view, so checking it again could drop an edge hidden since.
	 */
	CyEdgeViewSnapshotImpl edgeViewAt(int pos) {
		var views = snapshotEdgeViews;
		var view = views.get(pos);
		if(view == null) {
			view = new CyEdgeViewSnapshotImpl(this, geometry().topology.edges[pos]);
			var existing = views.compareAndExchange(pos, null, view);
			if(existing != null)
				view = existing;
		}
		return view;
	}
	
	private CyNodeViewSnapshotImpl getNodeViewByViewSuid(long suid) {
		int pos = geometry().topology.nodeIndex.get(suid);
		return pos < 0 ? null : getNodeViewAt(pos);
	}
	
	private CyEdgeViewSnapshotImpl getEdgeViewByViewSuid(long suid) {
		int pos = geometry().topology.edgeIndex.get(suid);
		return pos < 0 ? null : getEdgeViewAt(pos);
	}
	
	
	@Override
	public CyNetworkViewSnapshotImpl getNetworkSnapshot() {
		return this;
	}
	
	@Override
	public CyNetworkViewImpl getMutableNetworkView() {
		return networkView;
	}
	
	@Override
	public NetworkSpacialIndex2D getSpacialIndex2D() {
		return spacialIndex;
	}
	
	@Override
	public <T> T getViewDefault(VisualProperty<T> vp) {
		if(vp.getTargetDataType().equals(CyNode.class)) {
			return nodeVPs.getViewDefault(vp);
		} else if(vp.getTargetDataType().equals(CyEdge.class)) {
			return edgeVPs.getViewDefault(vp);
		} else if(vp.getTargetDataType().equals(CyNetwork.class)) {
			return netVPs.getViewDefault(vp);
		}
		return vp.getDefault();
	}
	
	// MKTODO
	// We cannot return the mutable version of the node and edge views, so we must create snapshot versions. 
	
	@Override
	public View<CyNode> getNodeView(CyNode node) {
		CyNodeViewImpl view = dataSuidToNode.getOrElse(node.getSUID(), null);
		return view == null ? null : getNodeViewByViewSuid(view.getSUID());
	}

	@Override
	public View<CyEdge> getEdgeView(CyEdge edge) {
		CyEdgeViewImpl view = dataSuidToEdge.getOrElse(edge.getSUID(), null);
		return view == null ? null : getEdgeViewByViewSuid(view.getSUID());
	}
	
	@Override
	public CyNodeViewSnapshotImpl getNodeView(long suid) {
		return getNodeViewByViewSuid(suid);
	}
	
	@Override
	public CyEdgeViewSnapshotImpl getEdgeView(long suid) {
		return getEdgeViewByViewSuid(suid);
	}
	
	@Override
	public View<CyNode> getMutableNodeView(long suid) {
		return getMutableNetworkView().getNodeView(suid);
	}

	@Override
	public View<CyEdge> getMutableEdgeView(long suid) {
		return getMutableNetworkView().getEdgeView(suid);
	}
	
	@Override
	public List<View<CyNode>> getNodeViews() {
		int n = geometry().topology.nodeCount();
		List<View<CyNode>> nodeViews = new ArrayList<>(n);
		for(int i = 0; i < n; i++) {
			var nv = getNodeViewAt(i);
			if(nv != null) {
				nodeViews.add(nv);
			}
		}
		return nodeViews;
	}
	
	@Override
	public Collection<View<CyEdge>> getEdgeViews() {
		int m = geometry().topology.edgeCount();
		List<View<CyEdge>> edgeViews = new ArrayList<>(m);
		for(int i = 0; i < m; i++) {
			var ev = getEdgeViewAt(i);
			if(ev != null) {
				edgeViews.add(ev);
			}
		}
		return edgeViews;
	}
	
	@Override
	public Collection<View<? extends CyIdentifiable>> getAllViews() {
		ArrayList<View<? extends CyIdentifiable>> list = new ArrayList<>();
		list.addAll(getNodeViews());
		list.addAll(getEdgeViews());
		list.add(this);
		return list;
	}

	public Double getEdgeZ(Long edgeViewSuid) {
		return edgeVPs.getVisualProperty(edgeViewSuid, BasicVisualLexicon.EDGE_Z_ORDER);
	}
	
	public boolean hasEdgeZ() {
		return edgeVPs.hasZ();
	}

	@Override
	public String getRendererId() {
		return rendererId;
	}

	@Override
	public int getNodeCount() {
		return viewSuidToNode.size();
	}

	public boolean isEmpty() {
		return viewSuidToNode.isEmpty();
	}
	
	@Override
	public int getEdgeCount() {
		return viewSuidToEdge.size();
	}

	@Override
	public Iterable<View<CyEdge>> getAdjacentEdgeIterable(View<CyNode> nodeView) {
		return getAdjacentEdgeIterable(nodeView.getSUID());
	}
	
	@Override
	public Iterable<View<CyEdge>> getAdjacentEdgeIterable(long nodeSuid) {
		var t = geometry().topology;
		int pos = t.nodeIndex.get(nodeSuid);
		if(pos < 0)
			return List.of();
		int start = t.adjStart[pos], end = t.adjStart[pos + 1];
		List<View<CyEdge>> result = new ArrayList<>(end - start);
		for(int k = start; k < end; k++) {
			var ev = getEdgeViewAt(t.adjEdge[k]);
			if(ev != null) {
				result.add(ev);
			}
		}
		return result;
	}
	
	@Override
	public SnapshotEdgeInfo getEdgeInfo(View<CyEdge> edge) {
		return (SnapshotEdgeInfo) edge;
	}
	
	@Override
	public SnapshotNodeInfo getNodeInfo(View<CyNode> node) {
		return (SnapshotNodeInfo) node;
	}
	
	@Override
	public Collection<View<CyNode>> getTrackedNodes(Object key) {
		java.util.HashSet<View<CyNode>> nodes = new java.util.HashSet<>();
		for(Long suid : nodeVPs.getTracked(key)) {
			View<CyNode> nv = getNodeView(suid);
			if(nv != null) {
				nodes.add(nv);
			}
		}
		return nodes;
	}
	
	@Override
	public int getTrackedNodeCount(Object key) {
		return nodeVPs.getTracked(key).size();
	}
	
	@Override
	public boolean isTrackedNodeKey(Object key) {
		return nodeVPs.isTrackedKey(key);
	}
	
	@Override
	public Collection<View<CyEdge>> getTrackedEdges(Object key) {
		java.util.HashSet<View<CyEdge>> edges = new java.util.HashSet<>();
		for(Long suid : edgeVPs.getTracked(key)) {
			View<CyEdge> ev = getEdgeView(suid);
			if(ev != null) {
				edges.add(ev);
			}
		}
		return edges;
	}

	@Override
	public int getTrackedEdgeCount(Object key) {
		return edgeVPs.getTracked(key).size();
	}
	
	@Override
	public boolean isTrackedEdgeKey(Object key) {
		return edgeVPs.isTrackedKey(key);
	}
	
	@Override
	public <T, V extends T> void setViewDefault(VisualProperty<? extends T> vp, V defaultValue) {
		throw new UnsupportedOperationException("Cannot modify view snapshot");
	}

	@Override
	public void dispose() {
	}

	@Override
	public void fitContent() {
	}

	@Override
	public void fitSelected() {
	}

	@Override
	public void updateView() {
	}

}
