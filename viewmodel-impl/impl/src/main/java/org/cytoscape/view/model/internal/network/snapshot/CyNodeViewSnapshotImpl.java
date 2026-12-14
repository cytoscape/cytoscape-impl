package org.cytoscape.view.model.internal.network.snapshot;

import org.cytoscape.model.CyNode;
import org.cytoscape.view.model.SnapshotNodeInfo;
import org.cytoscape.view.model.internal.base.VPStore;
import org.cytoscape.view.model.internal.network.CyNodeViewImpl;

public class CyNodeViewSnapshotImpl extends CyViewSnapshotBase<CyNode> implements SnapshotNodeInfo {

	private final CyNetworkViewSnapshotImpl parent;
	private final CyNodeViewImpl view;
	
	public final double x;
	public final double y;
	public final double w;
	public final double h;
	
	/** Position and size come from the snapshot's geometry, so they are the snapshot's values, not the live view's. */
	CyNodeViewSnapshotImpl(CyNetworkViewSnapshotImpl parent, CyNodeViewImpl view, double x, double y, double w, double h) {
		super(view.getSUID());
		this.parent = parent;
		this.view = view;
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
	}
	
	
	@Override
	public CyNetworkViewSnapshotImpl getNetworkSnapshot() {
		return parent;
	}
	
	@Override
	public Long getModelSUID() {
		return view.getModel().getSUID();
	}

	@Override
	public VPStore getVPStore() {
		return getNetworkSnapshot().nodeVPs;
	}

}
