package org.cytoscape.model.internal;

import static org.junit.Assert.assertEquals;

import java.util.List;

import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.NetworkTestSupport;
import org.cytoscape.model.events.RowSetRecord;
import org.cytoscape.model.events.RowsSetEvent;
import org.cytoscape.model.subnetwork.CyRootNetwork;
import org.cytoscape.model.subnetwork.CySubNetwork;
import org.junit.Before;
import org.junit.Test;

public class NetworkNameSetListenerTest {

	private CyRootNetwork root;
	private NetworkNameSetListener listener;

	@Before
	public void setUp() {
		var support = new NetworkTestSupport();
		var net = support.getNetwork();
		root = support.getRootNetworkFactory().getRootNetwork(net);
		listener = new NetworkNameSetListener(root);
		root.getDefaultNetworkTable().setTitle("galFiltered root default  network");
	}

	private void set(CyNetwork net, String column, Object value) {
		var row = net.getRow(net);
		var table = net.getDefaultNetworkTable();
		
		if (table.getColumn(column) == null)
			table.createColumn(column, value.getClass(), false);
		
		row.set(column, value);
		listener.handleEvent(new RowsSetEvent(table, List.of(new RowSetRecord(row, column, value, value))));
	}

	@Test
	public void testOtherColumnDoesNotRenameRootTables() { // CYTOSCAPE-12421
		set(root, "other", 33);
		assertEquals("galFiltered root default  network", root.getDefaultNetworkTable().getTitle());
	}

	@Test
	public void testNameRenamesRootTables() {
		set(root, CyNetwork.NAME, "renamed");
		assertEquals("renamed root default  network", root.getDefaultNetworkTable().getTitle());
		assertEquals("renamed root shared  node", root.getSharedNodeTable().getTitle());
	}

	@Test
	public void testNameRenamesSubNetworkTables() {
		CySubNetwork sub = root.addSubNetwork();
		set(sub, CyNetwork.NAME, "sub");
		assertEquals("sub default  network", sub.getDefaultNetworkTable().getTitle());
	}
}
