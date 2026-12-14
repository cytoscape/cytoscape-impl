package org.cytoscape.view.model.internal.network.snapshot;

import static org.cytoscape.view.presentation.property.BasicVisualLexicon.*;


import org.cytoscape.view.model.VisualProperty;
import org.cytoscape.view.model.internal.network.VPNodeStore;
import org.cytoscape.view.model.spacial.NetworkSpacialIndex2D;

import io.vavr.collection.Map;

/**
 * Position, size, z order and visibility of every node of a {@link SnapshotTopology}, in arrays, read from a
 * snapshot's node visual properties.
 * <p>
 * A later snapshot with the same topology and defaults reuses these arrays: as they are if none of those
 * properties changed in between (changing a node's color, say, or selecting it), otherwise a copy with only the
 * changed nodes read again. The node store records which nodes those are (VPNodeStore.isWatched).
 */
final class SnapshotGeometry {

	final SnapshotTopology topology;
	private final VPNodeStore nodeVPs;
	private final boolean isBVL;
	private final boolean neverHidden;

	final double[] x, y, w, h;
	/** Null when every node is visible. */
	final boolean[] visible;
	final double[] z;
	/** True when every visible node has the same z, so results need no sorting. */
	final boolean sameZ;
	/** Bounds of the visible nodes (all zero when there are none), indexed like NetworkSpacialIndex2D extents. */
	final double[] mbr = new double[4];

	/** Reads every node. */
	private SnapshotGeometry(SnapshotTopology topology, VPNodeStore nodeVPs, boolean isBVL, boolean neverHidden) {
		this.topology = topology;
		this.nodeVPs = nodeVPs;
		this.isBVL = isBVL;
		this.neverHidden = neverHidden;

		int n = topology.nodeCount();
		x = new double[n];
		y = new double[n];
		w = new double[n];
		h = new double[n];
		z = new double[n];
		visible = (isBVL && !neverHidden) ? new boolean[n] : null;
		Double zDefault = nodeVPs.getViewDefault(NODE_Z_LOCATION);
		for (int i = 0; i < n; i++)
			read(i, zDefault);
		sameZ = computeBounds();
	}

	/** Copies the arrays of an earlier geometry and reads the changed nodes again. */
	private SnapshotGeometry(SnapshotGeometry earlier, VPNodeStore nodeVPs, long[] changedSuids) {
		this.topology = earlier.topology;
		this.nodeVPs = nodeVPs;
		this.isBVL = earlier.isBVL;
		this.neverHidden = earlier.neverHidden;

		x = earlier.x.clone();
		y = earlier.y.clone();
		w = earlier.w.clone();
		h = earlier.h.clone();
		z = earlier.z.clone();
		visible = earlier.visible == null ? null : earlier.visible.clone();
		Double zDefault = nodeVPs.getViewDefault(NODE_Z_LOCATION);
		for (long suid : changedSuids) {
			int i = topology.nodeIndex.get(suid);
			if (i >= 0)
				read(i, zDefault);
		}
		sameZ = computeBounds();
	}

	/** Shares the arrays of an earlier geometry, when none of the properties in them changed. */
	private SnapshotGeometry(SnapshotGeometry earlier, VPNodeStore nodeVPs) {
		this.topology = earlier.topology;
		this.nodeVPs = nodeVPs;
		this.isBVL = earlier.isBVL;
		this.neverHidden = earlier.neverHidden;
		x = earlier.x;
		y = earlier.y;
		w = earlier.w;
		h = earlier.h;
		z = earlier.z;
		visible = earlier.visible;
		sameZ = earlier.sameZ;
		System.arraycopy(earlier.mbr, 0, mbr, 0, 4);
	}

	private void read(int i, Double zDefault) {
		Long suid = topology.nodes[i].getSUID();
		// The three maps are looked up once per node, then each property in them.
		var direct = nodeVPs.getDirectLocksMap(suid);
		var locks = nodeVPs.getAllLocksMap(suid);
		var values = nodeVPs.getVisualPropertiesMap(suid);
		// Queries sort by z in any lexicon; position and size only count with BasicVisualLexicon.
		Object zValue = get(direct, locks, values, NODE_Z_LOCATION);
		z[i] = zValue instanceof Number num ? num.doubleValue() : zDefault;
		if (!isBVL)
			return;
		x[i] = number(get(direct, locks, values, NODE_X_LOCATION));
		y[i] = number(get(direct, locks, values, NODE_Y_LOCATION));
		w[i] = number(get(direct, locks, values, NODE_WIDTH));
		h[i] = number(get(direct, locks, values, NODE_HEIGHT));
		if (visible != null)
			visible[i] = !Boolean.FALSE.equals(get(direct, locks, values, NODE_VISIBLE));
	}

	/** Sets mbr from the arrays; returns true if every visible node has the same z. */
	private boolean computeBounds() {
		boolean same = true;
		boolean anyVisible = false;
		double zFirst = 0;
		double xMin = 0, yMin = 0, xMax = 0, yMax = 0;
		for (int i = 0, n = x.length; i < n; i++) {
			if (visible != null && !visible[i])
				continue;
			double hw = w[i] / 2, hh = h[i] / 2;
			if (!anyVisible) {
				zFirst = z[i];
				xMin = x[i] - hw; xMax = x[i] + hw;
				yMin = y[i] - hh; yMax = y[i] + hh;
				anyVisible = true;
			} else {
				if (same && Double.compare(z[i], zFirst) != 0)
					same = false;
				xMin = Math.min(xMin, x[i] - hw);
				xMax = Math.max(xMax, x[i] + hw);
				yMin = Math.min(yMin, y[i] - hh);
				yMax = Math.max(yMax, y[i] + hh);
			}
		}
		mbr[NetworkSpacialIndex2D.X_MIN] = xMin;
		mbr[NetworkSpacialIndex2D.Y_MIN] = yMin;
		mbr[NetworkSpacialIndex2D.X_MAX] = xMax;
		mbr[NetworkSpacialIndex2D.Y_MAX] = yMax;
		return same;
	}

	/** The same lookup order as the views' getVisualProperty. */
	private Object get(Map<VisualProperty<?>,Object> direct, Map<VisualProperty<?>,Object> locks,
			Map<VisualProperty<?>,Object> values, VisualProperty<?> vp) {
		Object value = direct.getOrElse(vp, null);
		if (value == null)
			value = locks.getOrElse(vp, null);
		if (value == null)
			value = values.getOrElse(vp, null);
		if (value == null)
			value = nodeVPs.getViewDefault(vp);
		return value;
	}

	private static double number(Object value) {
		return value instanceof Number num ? num.doubleValue() : 0;
	}

	boolean isVisible(int i) {
		return visible == null || visible[i];
	}

	/**
	 * Geometry for a snapshot: the cached one if nothing in it changed, a patched copy if a few nodes changed,
	 * otherwise read from scratch.
	 */
	static SnapshotGeometry get(SnapshotGeometry cached, SnapshotTopology topology, VPNodeStore nodeVPs, boolean isBVL,
			boolean neverHidden) {
		if (cached == null || cached.topology != topology || cached.isBVL != isBVL || cached.neverHidden != neverHidden
				|| !cached.nodeVPs.sameDefaults(nodeVPs))
			return new SnapshotGeometry(topology, nodeVPs, isBVL, neverHidden);
		if (cached.nodeVPs.sameValues(nodeVPs))
			return cached;
		// Past about a quarter of the nodes, reading them all is as quick as copying and patching.
		long[] changed = nodeVPs.watchedChangesSince(cached.nodeVPs, Math.max(64, topology.nodeCount() / 4));
		if (changed == null)
			return new SnapshotGeometry(topology, nodeVPs, isBVL, neverHidden);
		if (changed.length == 0)
			return new SnapshotGeometry(cached, nodeVPs);
		return new SnapshotGeometry(cached, nodeVPs, changed);
	}
}
