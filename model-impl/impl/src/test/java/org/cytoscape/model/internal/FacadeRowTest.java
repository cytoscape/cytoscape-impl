package org.cytoscape.model.internal;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.cytoscape.event.DummyCyEventHelper;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.model.CyRow;
import org.cytoscape.model.CyTable;
import org.cytoscape.model.NetworkTestSupport;
import org.cytoscape.model.subnetwork.CyRootNetwork;
import org.cytoscape.model.subnetwork.CySubNetwork;
import org.junit.Test;

/**
 * Rows of facade tables (a network's default tables and the shared tables) must be the same object every time
 * they are asked for, also when several facades wrap the same table and when threads ask at the same time.
 */
public class FacadeRowTest {

	private final NetworkTestSupport support = new NetworkTestSupport();

	@Test
	public void testSameRowEveryTime() {
		CyNetwork network = support.getNetwork();
		CyRootNetwork root = ((CySubNetwork) network).getRootNetwork();
		CyNode node = network.addNode();
		CyNetwork network2 = root.addSubNetwork(List.of(node), List.of());

		for (CyTable table : List.of(network.getDefaultNodeTable(), network2.getDefaultNodeTable(),
				root.getSharedNodeTable(), root.getDefaultNodeTable())) {
			CyRow row = table.getRow(node.getSUID());
			assertSame(table.getTitle(), row, table.getRow(node.getSUID()));
			assertSame(table.getTitle(), table, row.getTable());
		}
		assertSame(network.getRow(node), network.getRow(node));
		assertNotSame(network.getRow(node), network2.getRow(node));
	}

	@Test
	public void testTwoFacadesOverOneTable() {
		CyNetwork network = support.getNetwork();
		CyRootNetwork root = ((CySubNetwork) network).getRootNetwork();
		CyNode node = network.addNode();
		CyTable rawShared = root.getTable(CyNode.class, CyRootNetwork.SHARED_ATTRS);

		// The root network's facade already wraps the raw shared table; a second facade must keep its own rows.
		CyTable first = root.getSharedNodeTable();
		CyTable second = new SharedTableFacade(rawShared, root, CyNode.class, support.getNetworkTableManager(), new DummyCyEventHelper());
		CyRow firstRow = first.getRow(node.getSUID());
		CyRow secondRow = second.getRow(node.getSUID());
		assertNotSame(firstRow, secondRow);
		assertSame(firstRow, first.getRow(node.getSUID()));
		assertSame(secondRow, second.getRow(node.getSUID()));
		assertSame(second, secondRow.getTable());

		// Same when the second facade is the first to ask for a row.
		CyNode node2 = network.addNode();
		CyRow secondRow2 = second.getRow(node2.getSUID());
		CyRow firstRow2 = first.getRow(node2.getSUID());
		assertNotSame(firstRow2, secondRow2);
		assertSame(secondRow2, second.getRow(node2.getSUID()));
		assertSame(firstRow2, first.getRow(node2.getSUID()));
	}

	@Test
	public void testSameRowAcrossThreads() throws Exception {
		CyNetwork network = support.getNetwork();
		CyRootNetwork root = ((CySubNetwork) network).getRootNetwork();
		List<CyNode> nodes = new ArrayList<>();
		for (int i = 0; i < 2000; i++)
			nodes.add(network.addNode());
		CyTable[] tables = { root.getSharedNodeTable(), root.getDefaultNodeTable(), network.getDefaultNodeTable() };

		int threads = 8;
		ExecutorService pool = Executors.newFixedThreadPool(threads);
		try {
			CountDownLatch start = new CountDownLatch(1);
			List<Future<CyRow[][]>> results = new ArrayList<>();
			for (int t = 0; t < threads; t++) {
				results.add(pool.submit(() -> {
					start.await();
					CyRow[][] rows = new CyRow[tables.length][nodes.size()];
					for (int i = 0; i < nodes.size(); i++)
						for (int j = 0; j < tables.length; j++)
							rows[j][i] = tables[j].getRow(nodes.get(i).getSUID());
					return rows;
				}));
			}
			start.countDown();

			CyRow[][] first = results.get(0).get(30, TimeUnit.SECONDS);
			for (var result : results) {
				CyRow[][] rows = result.get(30, TimeUnit.SECONDS);
				for (int j = 0; j < tables.length; j++)
					for (int i = 0; i < nodes.size(); i++)
						assertSame(first[j][i], rows[j][i]);
			}
		} finally {
			pool.shutdownNow();
		}
	}

	@Test
	public void testVirtualColumnValues() {
		CyNetwork network = support.getNetwork();
		CyRootNetwork root = ((CySubNetwork) network).getRootNetwork();
		CyTable shared = root.getSharedNodeTable();
		network.getDefaultNodeTable().createColumn("score", Double.class, false);
		network.getDefaultNodeTable().createListColumn("tags", String.class, false);
		CyNode node = network.addNode();
		assertTrue(network.getDefaultNodeTable().getColumn("score").getVirtualColumnInfo().isVirtual());

		// Values set through the default table's virtual column land in the shared table, and back.
		network.getRow(node).set("score", 2.5);
		assertEquals(Double.valueOf(2.5), shared.getRow(node.getSUID()).get("score", Double.class));
		shared.getRow(node.getSUID()).set("score", 4.0);
		assertEquals(Double.valueOf(4.0), network.getRow(node).get("score", Double.class));
		assertEquals(4.0, network.getRow(node).getRaw("score"));
		assertTrue(network.getRow(node).isSet("score"));

		network.getRow(node).set("tags", List.of("a", "b"));
		assertEquals(List.of("a", "b"), shared.getRow(node.getSUID()).getList("tags", String.class));

		network.getRow(node).set("score", null);
		assertNull(shared.getRow(node.getSUID()).get("score", Double.class));
		assertEquals(Double.valueOf(1.0), network.getRow(node).get("score", Double.class, 1.0));
	}
}
