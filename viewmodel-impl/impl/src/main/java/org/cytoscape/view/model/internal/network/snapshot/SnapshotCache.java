package org.cytoscape.view.model.internal.network.snapshot;

/**
 * Kept by a network view for its snapshots: the arrays the last snapshot built, which the next snapshot reuses
 * if nothing they were built from has changed.
 */
public final class SnapshotCache {
	volatile SnapshotTopology topology;
	volatile SnapshotGeometry geometry;
}
