package org.cytoscape.view.model.network;

import static org.cytoscape.view.model.network.NetworkViewTestUtils.*;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.*;
import static org.junit.Assert.*;

import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.cytoscape.model.CyEdge;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.model.NetworkTestSupport;
import org.cytoscape.event.CyEventHelper;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.view.model.CyNetworkViewSnapshot;
import org.cytoscape.view.model.VisualLexicon;
import org.cytoscape.view.model.VisualProperty;
import org.cytoscape.view.model.spacial.EdgeSpacialIndex2DEnumerator;
import org.cytoscape.view.model.internal.network.CyNetworkViewFactoryProviderImpl;
import org.cytoscape.view.presentation.property.BasicVisualLexicon;
import org.cytoscape.view.presentation.property.NullVisualProperty;
import org.cytoscape.view.model.NullDataType;
import org.cytoscape.view.model.View;
import org.cytoscape.view.model.internal.network.CyNetworkViewImpl;
import org.junit.Test;

/**
 * Snapshots share their arrays with later snapshots when nothing changed in between. These check that a change
 * in between is seen by the next snapshot and not by the earlier one.
 */
public class SnapshotReuseTest {

	private NetworkTestSupport networkSupport = new NetworkTestSupport();

	private static float[] extents(CyNetworkViewSnapshot snapshot, View<CyNode> nv) {
		float[] ext = new float[4];
		assertTrue(snapshot.getSpacialIndex2D().get(nv.getSUID(), ext));
		return ext;
	}

	@Test
	public void testMovedNodeSeenByNextSnapshotOnly() {
		CyNetwork network = networkSupport.getNetwork();
		CyNode n1 = network.addNode();
		CyNode n2 = network.addNode();
		CyNetworkViewImpl networkView = createNetworkView(network);
		View<CyNode> nv1 = networkView.getNodeView(n1);
		setGeometry(nv1, 0, 0, 2, 2, 0);
		setGeometry(networkView.getNodeView(n2), 10, 10, 2, 2, 0);

		CyNetworkViewSnapshot before = networkView.createSnapshot();
		assertArrayEquals(new float[] {-1, -1, 1, 1}, extents(before, nv1), 0);
		CyNetworkViewSnapshot same = networkView.createSnapshot();
		assertArrayEquals(new float[] {-1, -1, 1, 1}, extents(same, nv1), 0);

		nv1.setVisualProperty(NODE_X_LOCATION, 20.0);
		CyNetworkViewSnapshot after = networkView.createSnapshot();
		assertArrayEquals(new float[] {19, -1, 21, 1}, extents(after, nv1), 0);
		assertMBR(after, 9, -1, 21, 11);

		// The earlier snapshot keeps its values, also in node views made after the change.
		assertArrayEquals(new float[] {-1, -1, 1, 1}, extents(before, nv1), 0);
		assertMBR(before, -1, -1, 11, 11);
		View<CyNode> snapNode = before.getNodeView(nv1.getSUID());
		Object x = snapNode.getVisualProperty(NODE_X_LOCATION); // setGeometry stores floats
		assertEquals(0.0, ((Number) x).doubleValue(), 0);
	}

	@Test
	public void testLockedValueSeenByNextSnapshot() {
		CyNetwork network = networkSupport.getNetwork();
		CyNode n1 = network.addNode();
		CyNetworkViewImpl networkView = createNetworkView(network);
		View<CyNode> nv1 = networkView.getNodeView(n1);
		setGeometry(nv1, 0, 0, 2, 2, 0);
		networkView.createSnapshot().getSpacialIndex2D().queryAll();

		nv1.setLockedValue(NODE_WIDTH, 10.0);
		assertArrayEquals(new float[] {-5, -1, 5, 1}, extents(networkView.createSnapshot(), nv1), 0);
		nv1.clearValueLock(NODE_WIDTH);
		assertArrayEquals(new float[] {-1, -1, 1, 1}, extents(networkView.createSnapshot(), nv1), 0);
	}

	@Test
	public void testDefaultChangeSeenByNextSnapshot() {
		CyNetwork network = networkSupport.getNetwork();
		CyNode n1 = network.addNode();
		CyNetworkViewImpl networkView = createNetworkView(network);
		View<CyNode> nv1 = networkView.getNodeView(n1);
		nv1.setVisualProperty(NODE_X_LOCATION, 0.0);
		nv1.setVisualProperty(NODE_Y_LOCATION, 0.0);
		networkView.setViewDefault(NODE_WIDTH, 4.0);
		networkView.setViewDefault(NODE_HEIGHT, 4.0);
		assertArrayEquals(new float[] {-2, -2, 2, 2}, extents(networkView.createSnapshot(), nv1), 0);

		networkView.setViewDefault(NODE_WIDTH, 8.0);
		assertArrayEquals(new float[] {-4, -2, 4, 2}, extents(networkView.createSnapshot(), nv1), 0);
	}

	@Test
	public void testHiddenNodeAndItsEdges() {
		CyNetwork network = networkSupport.getNetwork();
		CyNode n1 = network.addNode();
		CyNode n2 = network.addNode();
		CyNode n3 = network.addNode();
		CyEdge e12 = network.addEdge(n1, n2, false);
		CyEdge e23 = network.addEdge(n2, n3, false);
		CyNetworkViewImpl networkView = createNetworkView(network);
		setGeometry(networkView.getNodeView(n1), 0, 0, 2, 2, 0);
		setGeometry(networkView.getNodeView(n2), 5, 0, 2, 2, 0);
		setGeometry(networkView.getNodeView(n3), 10, 0, 2, 2, 0);

		CyNetworkViewSnapshot before = networkView.createSnapshot();
		assertEquals(2, before.getSpacialIndex2D().queryAllEdges(null).size());

		networkView.getNodeView(n3).setVisualProperty(NODE_VISIBLE, false);
		CyNetworkViewSnapshot after = networkView.createSnapshot();
		var index = after.getSpacialIndex2D();
		assertEquals(2, index.queryAllNodes(null).size());
		assertFalse(index.exists(networkView.getNodeView(n3).getSUID()));
		assertNull(after.getNodeView(n3));
		assertNull(after.getEdgeView(e23));
		assertNotNull(after.getEdgeView(e12));
		var edges = index.queryAllEdges(null);
		assertEquals(1, edges.size());
		assertEquals(networkView.getEdgeView(e12).getSUID(), edges.nextEdge().getSUID());
		assertEquals(1, toSet(after.getAdjacentEdgeIterable(networkView.getNodeView(n2).getSUID())).size());
		assertMBR(after, -1, -1, 6, 1);

		// The earlier snapshot still has all three nodes.
		assertEquals(3, before.getSpacialIndex2D().queryAllNodes(null).size());
		assertNotNull(before.getNodeView(n3));
	}

	@Test
	public void testAddedAndRemovedElements() {
		CyNetwork network = networkSupport.getNetwork();
		CyNode n1 = network.addNode();
		CyNode n2 = network.addNode();
		CyEdge e12 = network.addEdge(n1, n2, true);
		CyNetworkViewImpl networkView = createNetworkView(network);
		setGeometry(networkView.getNodeView(n1), 0, 0, 2, 2, 0);
		setGeometry(networkView.getNodeView(n2), 5, 0, 2, 2, 0);
		CyNetworkViewSnapshot before = networkView.createSnapshot();
		assertEquals(1, before.getSpacialIndex2D().queryAllEdges(null).size());

		CyNode n3 = network.addNode();
		CyEdge e13 = network.addEdge(n1, n3, true);
		CyEdge loop = network.addEdge(n3, n3, true);
		networkView.addNode(n3);
		networkView.addEdge(e13);
		networkView.addEdge(loop);
		setGeometry(networkView.getNodeView(n3), 10, 0, 2, 2, 0);
		CyNetworkViewSnapshot added = networkView.createSnapshot();
		assertEquals(3, added.getNodeCount());
		assertEquals(3, added.getSpacialIndex2D().queryAllEdges(null).size());
		assertEquals(2, toSet(added.getAdjacentEdgeIterable(networkView.getNodeView(n3).getSUID())).size());
		var source = added.getEdgeInfo(added.getEdgeView(e13)).getSourceNodeView();
		assertEquals(networkView.getNodeView(n1).getSUID(), source.getSUID());

		// Only the edges of nodes in the queried area, each once.
		var right = added.getSpacialIndex2D().queryOverlapEdges(9, -1, 11, 1, null);
		assertEquals(2, right.size());

		networkView.removeNode(n1);
		CyNetworkViewSnapshot removed = networkView.createSnapshot();
		assertEquals(2, removed.getNodeCount());
		assertEquals(1, removed.getEdgeCount());
		assertNull(removed.getEdgeView(e12));
		assertEquals(1, removed.getSpacialIndex2D().queryAllEdges(null).size());

		assertEquals(1, before.getEdgeCount());
		assertNotNull(before.getEdgeView(e12));
	}

	@Test
	public void testNodeViewsAreStableWithinSnapshot() throws Exception {
		CyNetwork network = networkSupport.getNetwork();
		for (int i = 0; i < 500; i++)
			network.addNode();
		CyNetworkViewImpl networkView = createNetworkView(network);
		CyNetworkViewSnapshot snapshot = networkView.createSnapshot();
		var views = new Map[8];
		Thread[] threads = new Thread[views.length];
		for (int t = 0; t < threads.length; t++) {
			int k = t;
			threads[t] = new Thread(() -> {
				var map = new java.util.HashMap<Long,View<CyNode>>();
				for (CyNode n : network.getNodeList())
					map.put(n.getSUID(), snapshot.getNodeView(n));
				views[k] = map;
			});
		}
		for (Thread t : threads)
			t.start();
		for (Thread t : threads)
			t.join();
		for (CyNode n : network.getNodeList())
			for (int t = 1; t < views.length; t++)
				assertSame(views[0].get(n.getSUID()), views[t].get(n.getSUID()));
	}

	/** A grid of nodes, with every snapshot's index compared against the live views. */
	private static void assertMatchesLiveViews(CyNetworkViewImpl networkView, CyNetworkViewSnapshot snapshot) {
		var index = snapshot.getSpacialIndex2D();
		float xMin = Float.MAX_VALUE, xMax = -Float.MAX_VALUE;
		for (View<CyNode> nv : networkView.getNodeViews()) {
			double x = ((Number) nv.getVisualProperty(NODE_X_LOCATION)).doubleValue();
			double y = ((Number) nv.getVisualProperty(NODE_Y_LOCATION)).doubleValue();
			double w = ((Number) nv.getVisualProperty(NODE_WIDTH)).doubleValue();
			double h = ((Number) nv.getVisualProperty(NODE_HEIGHT)).doubleValue();
			float[] ext = new float[4];
			assertTrue(index.get(nv.getSUID(), ext));
			assertArrayEquals(new float[] {(float) (x - w / 2), (float) (y - h / 2), (float) (x + w / 2), (float) (y + h / 2)}, ext, 0);
			xMin = Math.min(xMin, ext[0]);
			xMax = Math.max(xMax, ext[2]);
		}
		float[] mbr = new float[4];
		index.getMBR(mbr);
		assertEquals(xMin, mbr[0], 0);
		assertEquals(xMax, mbr[2], 0);
	}

	private static CyNetworkViewImpl grid(CyNetwork network, int n) {
		for (int i = 0; i < n; i++)
			network.addNode();
		CyNetworkViewImpl networkView = createNetworkView(network);
		int i = 0;
		for (View<CyNode> nv : networkView.getNodeViews()) {
			setGeometry(nv, (i % 20) * 10, (i / 20) * 10, 4, 4, 0);
			i++;
		}
		return networkView;
	}

	@Test
	public void testOtherPropertyChangesKeepGeometry() {
		CyNetworkViewImpl networkView = grid(networkSupport.getNetwork(), 200);
		networkView.createSnapshot().getSpacialIndex2D().queryAll();
		for (View<CyNode> nv : networkView.getNodeViews())
			nv.setVisualProperty(NODE_SELECTED, true);
		assertMatchesLiveViews(networkView, networkView.createSnapshot());
	}

	@Test
	public void testFewMovesAmongOtherChanges() {
		CyNetworkViewImpl networkView = grid(networkSupport.getNetwork(), 200);
		var nodes = new java.util.ArrayList<>(networkView.getNodeViews());
		networkView.createSnapshot().getSpacialIndex2D().queryAll();
		for (int round = 0; round < 5; round++) {
			nodes.get(round).setVisualProperty(NODE_SELECTED, true);
			nodes.get(round * 7).setVisualProperty(NODE_X_LOCATION, 1000.0 + round);
			nodes.get(round * 11).setLockedValue(NODE_SIZE, 30.0); // locks width and height too
			nodes.get(round * 13).setVisualProperty(NODE_Z_LOCATION, (double) round);
			assertMatchesLiveViews(networkView, networkView.createSnapshot());
		}
		nodes.get(11).clearValueLock(NODE_SIZE);
		assertMatchesLiveViews(networkView, networkView.createSnapshot());
	}

	@Test
	public void testManyMoves() {
		CyNetworkViewImpl networkView = grid(networkSupport.getNetwork(), 200);
		networkView.createSnapshot().getSpacialIndex2D().queryAll();
		for (View<CyNode> nv : networkView.getNodeViews())
			nv.setVisualProperty(NODE_Y_LOCATION, -5.0);
		assertMatchesLiveViews(networkView, networkView.createSnapshot());
		// More changes than the log keeps.
		View<CyNode> nv = networkView.getNodeViews().iterator().next();
		for (int i = 0; i < 70_000; i++)
			nv.setVisualProperty(NODE_X_LOCATION, (double) i);
		assertMatchesLiveViews(networkView, networkView.createSnapshot());
	}

	@Test
	public void testSnapshotsBuiltOutOfOrder() {
		CyNetworkViewImpl networkView = grid(networkSupport.getNetwork(), 50);
		View<CyNode> nv = networkView.getNodeViews().iterator().next();
		CyNetworkViewSnapshot older = networkView.createSnapshot();
		nv.setVisualProperty(NODE_X_LOCATION, 500.0);
		CyNetworkViewSnapshot newer = networkView.createSnapshot();
		assertEquals(498f, extents(newer, nv)[0], 0);
		// The older snapshot builds its arrays after the newer one did.
		assertEquals(-2f, extents(older, nv)[0], 0);
		nv.setVisualProperty(NODE_X_LOCATION, 600.0);
		assertMatchesLiveViews(networkView, networkView.createSnapshot());
	}

	@Test
	public void testNonBasicLexiconQueriesSortByZ() {
		// A lexicon that is not a BasicVisualLexicon: queries ignore position and size but still sort by z.
		VisualProperty<NullDataType> rootVp = new NullVisualProperty("ROOT", "root");
		VisualLexicon lexicon = mock(VisualLexicon.class, delegatesTo(new BasicVisualLexicon(rootVp)));
		CyServiceRegistrar registrar = mock(CyServiceRegistrar.class);
		when(registrar.getService(CyEventHelper.class)).thenReturn(mock(CyEventHelper.class));
		var provider = new CyNetworkViewFactoryProviderImpl(registrar);
		var factory = provider.createNetworkViewFactory(lexicon, "test", provider.createConfig(lexicon));

		CyNetwork network = networkSupport.getNetwork();
		CyNode n1 = network.addNode();
		CyNode n2 = network.addNode();
		CyNetworkViewImpl networkView = (CyNetworkViewImpl) factory.createNetworkView(network);
		View<CyNode> nv1 = networkView.getNodeView(n1);
		View<CyNode> nv2 = networkView.getNodeView(n2);
		nv1.setVisualProperty(NODE_Z_LOCATION, 10.0);
		nv2.setVisualProperty(NODE_Z_LOCATION, -10.0);

		List<Long> order = enumToList(networkView.createSnapshot().getSpacialIndex2D().queryAll());
		assertEquals(List.of(nv2.getSUID(), nv1.getSUID()), order);

		// And the other way round, so the order can't come from the topology alone.
		nv1.setVisualProperty(NODE_Z_LOCATION, -10.0);
		nv2.setVisualProperty(NODE_Z_LOCATION, 10.0);
		order = enumToList(networkView.createSnapshot().getSpacialIndex2D().queryAll());
		assertEquals(List.of(nv1.getSUID(), nv2.getSUID()), order);
	}

	@Test
	public void testEdgeHiddenAfterQueryStillEnumerated() {
		CyNetwork network = networkSupport.getNetwork();
		CyNode n1 = network.addNode();
		CyNode n2 = network.addNode();
		CyNode n3 = network.addNode();
		CyEdge e1 = network.addEdge(n1, n2, false);
		network.addEdge(n2, n3, false);
		CyNetworkViewImpl networkView = createNetworkView(network);
		setGeometry(networkView.getNodeView(n1), 0, 0, 2, 2, 0);
		setGeometry(networkView.getNodeView(n2), 10, 0, 2, 2, 0);
		setGeometry(networkView.getNodeView(n3), 20, 0, 2, 2, 0);
		networkView.getNodeView(n3).setVisualProperty(NODE_VISIBLE, false); // so the view is no longer never-hidden
		networkView.getNodeView(n3).setVisualProperty(NODE_VISIBLE, true);

		CyNetworkViewSnapshot snapshot = networkView.createSnapshot();
		EdgeSpacialIndex2DEnumerator edges = snapshot.getSpacialIndex2D().queryAllEdges(null);
		assertEquals(2, edges.size());
		// Edge visibility is read from the live view: hiding an edge after the query must not make it come back null.
		networkView.getEdgeView(e1).setVisualProperty(EDGE_VISIBLE, false);
		int count = 0;
		while (edges.hasNext()) {
			assertNotNull(edges.nextEdge());
			count++;
		}
		assertEquals(2, count);
	}
}
