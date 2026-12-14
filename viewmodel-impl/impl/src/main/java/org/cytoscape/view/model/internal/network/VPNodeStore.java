package org.cytoscape.view.model.internal.network;

import org.cytoscape.model.CyNode;
import org.cytoscape.view.model.VisualLexicon;
import org.cytoscape.view.model.VisualProperty;
import org.cytoscape.view.model.internal.base.VPStore;
import org.cytoscape.view.model.internal.base.VPStoreViewConfig;
import org.cytoscape.view.presentation.property.BasicVisualLexicon;

public class VPNodeStore extends VPStore {

	public VPNodeStore(VisualLexicon visualLexicon, VPStoreViewConfig config) {
		super(CyNode.class, visualLexicon, config);
	}
	
	private VPNodeStore(VPNodeStore other) {
		super(other);
	}
	
	/** The properties snapshots keep in arrays for spatial queries; see SnapshotGeometry. */
	@Override
	protected boolean isWatched(VisualProperty<?> vp) {
		return vp == BasicVisualLexicon.NODE_X_LOCATION
			|| vp == BasicVisualLexicon.NODE_Y_LOCATION
			|| vp == BasicVisualLexicon.NODE_WIDTH
			|| vp == BasicVisualLexicon.NODE_HEIGHT
			|| vp == BasicVisualLexicon.NODE_Z_LOCATION
			|| vp == BasicVisualLexicon.NODE_VISIBLE;
	}
	
	@Override
	public VPNodeStore createSnapshot() {
		return new VPNodeStore(this);
	}

}
