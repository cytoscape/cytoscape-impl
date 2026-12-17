package org.cytoscape.tableimport.internal.task;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.cytoscape.application.CyApplicationManager;
import org.cytoscape.io.read.CyTableReader;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNetworkManager;
import org.cytoscape.model.CyNetworkTableManager;
import org.cytoscape.model.CyNode;
import org.cytoscape.model.CyTable;
import org.cytoscape.model.CyTableManager;
import org.cytoscape.model.NetworkTestSupport;
import org.cytoscape.model.TableTestSupport;
import org.cytoscape.model.subnetwork.CyRootNetwork;
import org.cytoscape.model.subnetwork.CyRootNetworkManager;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.tableimport.internal.task.ImportTableDataTask.TableType;
import org.cytoscape.work.TaskMonitor;
import org.junit.Before;
import org.junit.Test;

/*
 * #%L
 * Cytoscape Table Import Impl (table-import-impl)
 * $Id:$
 * $HeadURL:$
 * %%
 * Copyright (C) 2006 - 2026 The Cytoscape Consortium
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as
 * published by the Free Software Foundation, either version 2.1 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Lesser Public License for more details.
 *
 * You should have received a copy of the GNU General Lesser Public
 * License along with this program.  If not, see
 * <http://www.gnu.org/licenses/lgpl-2.1.html>.
 * #L%
 */

/**
 * CYTOSCAPE-13174: a failed table import (no rows copied) must not add columns to the target network.
 */
public class ImportTableDataTaskTest {

	private static final String NEW_COL = "type";

	private NetworkTestSupport netSupport;
	private TableTestSupport tableSupport;
	private CyServiceRegistrar serviceRegistrar;
	private CyApplicationManager appMgr;
	private TaskMonitor tm;

	@Before
	public void setUp() {
		netSupport = new NetworkTestSupport();
		tableSupport = new TableTestSupport();
		serviceRegistrar = mock(CyServiceRegistrar.class);
		appMgr = mock(CyApplicationManager.class);
		tm = mock(TaskMonitor.class);

		when(serviceRegistrar.getService(CyApplicationManager.class)).thenReturn(appMgr);
		when(serviceRegistrar.getService(CyNetworkManager.class)).thenReturn(netSupport.getNetworkManager());
		when(serviceRegistrar.getService(CyRootNetworkManager.class)).thenReturn(netSupport.getRootNetworkFactory());
		when(serviceRegistrar.getService(CyNetworkTableManager.class)).thenReturn(netSupport.getNetworkTableManager());
		when(serviceRegistrar.getService(CyTableManager.class)).thenReturn(mock(CyTableManager.class));
	}

	@Test
	public void testEmptyNetworkCollectionImportAddsNoColumns() throws Exception {
		var net = createNetwork();

		runImport(ImportTableDataTask.NETWORK_COLLECTION);

		assertColumnAbsent(net);
	}

	@Test
	public void testEmptyNetworkSelectionImportAddsNoColumns() throws Exception {
		var net = createNetwork();

		runImport(ImportTableDataTask.NETWORK_SELECTION);

		assertColumnAbsent(net);
	}

	@Test
	public void testNoMatchingKeysCollectionImportAddsNoColumns() throws Exception {
		var net = createNetwork("Unrelated 1", "Unrelated 2");

		runImport(ImportTableDataTask.NETWORK_COLLECTION);

		assertColumnAbsent(net);
	}

	@Test
	public void testNoMatchingKeysSelectionImportAddsNoColumns() throws Exception {
		var net = createNetwork("Unrelated 1", "Unrelated 2");

		runImport(ImportTableDataTask.NETWORK_SELECTION);

		assertColumnAbsent(net);
	}

	@Test
	public void testSuccessfulCollectionImportAddsColumn() throws Exception {
		var net = createNetwork("File A", "Unrelated");

		runImport(ImportTableDataTask.NETWORK_COLLECTION);

		var nodeTable = net.getDefaultNodeTable();
		assertNotNull(nodeTable.getColumn(NEW_COL));
		var root = netSupport.getRootNetworkFactory().getRootNetwork(net);
		assertNotNull(root.getTable(CyNode.class, CyRootNetwork.SHARED_DEFAULT_ATTRS).getColumn(NEW_COL));
		assertEquals("summary", getNodeValue(net, "File A"));
		assertNull(getNodeValue(net, "Unrelated"));
	}

	@Test
	public void testSuccessfulSelectionImportAddsColumn() throws Exception {
		var net = createNetwork("File B");

		runImport(ImportTableDataTask.NETWORK_SELECTION);

		assertNotNull(net.getDefaultNodeTable().getColumn(NEW_COL));
		assertEquals("summary", getNodeValue(net, "File B"));
	}

	@Test
	public void testExistingColumnIsKeptWhenNothingImported() throws Exception {
		var net = createNetwork();
		net.getDefaultNodeTable().createColumn(NEW_COL, String.class, false);

		runImport(ImportTableDataTask.NETWORK_COLLECTION);

		// The column was there before the import, so the rollback must not remove it
		assertNotNull(net.getDefaultNodeTable().getColumn(NEW_COL));
	}

	@Test
	public void testExceptionDuringCollectionImportRemovesColumns() {
		assertExceptionRollsBack(ImportTableDataTask.NETWORK_COLLECTION);
	}

	@Test
	public void testExceptionDuringSelectionImportRemovesColumns() {
		assertExceptionRollsBack(ImportTableDataTask.NETWORK_SELECTION);
	}

	@Test
	@SuppressWarnings("unchecked")
	public void testFailedImportReportsNoMappedTables() throws Exception {
		createNetwork();

		for (var where : List.of(ImportTableDataTask.NETWORK_COLLECTION, ImportTableDataTask.NETWORK_SELECTION)) {
			var task = runImport(where);

			assertTrue(where, ((List<CyTable>) task.getResults(List.class)).isEmpty());
		}
	}

	@Test
	@SuppressWarnings("unchecked")
	public void testSuccessfulImportReportsMappedTables() throws Exception {
		createNetwork("File A");

		for (var where : List.of(ImportTableDataTask.NETWORK_COLLECTION, ImportTableDataTask.NETWORK_SELECTION)) {
			var task = runImport(where);

			assertFalse(where, ((List<CyTable>) task.getResults(List.class)).isEmpty());
		}
	}

	// ---- CYTOSCAPE-12903 ----

	@Test
	public void testCopiedCountIsRowsNotValues() throws Exception {
		createNetwork("File A", "File B", "Unrelated");
		var source = createSourceTable();
		source.createColumn("second", String.class, false);
		source.getRow("File A").set("second", "x");

		for (var where : List.of(ImportTableDataTask.NETWORK_COLLECTION, ImportTableDataTask.NETWORK_SELECTION)) {
			var monitor = mock(TaskMonitor.class);
			var task = newTask(where, source);
			task.run(monitor);
			// Two nodes matched; with two columns each that used to say 4
			verify(monitor).setStatusMessage("Copied 2 rows");
			assertFalse(where, task.isNothingImported());
		}
	}

	@Test
	public void testNothingImportedWhenNoKeysMatch() throws Exception {
		createNetwork("Unrelated 1", "Unrelated 2");

		for (var where : List.of(ImportTableDataTask.NETWORK_COLLECTION, ImportTableDataTask.NETWORK_SELECTION))
			assertTrue(where, runImport(where).isNothingImported());
	}

	@Test
	public void testNoTimedPopUpWhenRetryIsOffered() throws Exception {
		createNetwork("Unrelated");

		for (var where : List.of(ImportTableDataTask.NETWORK_COLLECTION, ImportTableDataTask.NETWORK_SELECTION)) {
			var monitor = mock(TaskMonitor.class);
			var task = newTask(where, createSourceTable());
			task.setRetryOffered(true);
			task.run(monitor);

			// Whoever runs the task asks instead, so it only logs the warning
			verify(monitor).showMessage(eq(TaskMonitor.Level.WARN), anyString());
			verify(monitor, never()).showMessage(any(), anyString(), anyInt());
		}
	}

	@Test
	public void testSettingsCarryOverToANewTask() throws Exception {
		var net = createNetwork("File A");
		net.getDefaultNodeTable().createColumn("alias", String.class, false);

		var first = newTask(ImportTableDataTask.NETWORK_SELECTION, createSourceTable());
		first.getKeyColumnForMappingNetworkList().setSelectedValue("alias");
		first.caseSensitiveNetworkKeys = false;
		first.newTableName = "Renamed";

		var second = newTask(ImportTableDataTask.NETWORK_COLLECTION, createSourceTable());
		second.applySettings(first.getSettings());

		assertEquals(ImportTableDataTask.NETWORK_SELECTION, second.getWhereImportTable().getSelectedValue());
		assertEquals("alias", second.getKeyColumnForMappingNetworkList().getSelectedValue());
		assertFalse(second.caseSensitiveNetworkKeys);
		assertEquals("Renamed", second.newTableName);
		assertEquals(List.of("Network"), second.getTargetNetworkList().getSelectedValues());
		assertEquals("alias", second.getNetworkKeyColumn());
	}

	@Test
	public void testSettingsThatNoLongerApplyAreSkipped() throws Exception {
		createNetwork("File A");
		var task = newTask(ImportTableDataTask.NETWORK_COLLECTION, createSourceTable());
		var settings = task.getSettings();

		var gone = new ImportTableDataTask.Settings(settings.whereImportTable(), "Deleted Collection",
				settings.dataTypeTargetForNetworkCollection(), "no such column", true, List.of("Deleted Network"),
				settings.dataTypeTargetForNetworkList(), "no such column", true, null);
		task.applySettings(gone);

		assertEquals("Network Collection", task.getTargetNetworkCollection().getSelectedValue());
		assertEquals(settings.keyColumnForMapping(), task.getKeyColumnForMapping().getSelectedValue());
		assertEquals(List.of("Network"), task.getTargetNetworkList().getSelectedValues());
		assertEquals(settings.newTableName(), task.newTableName);
	}

	// ---- CYTOSCAPE-13204: collection import when networks have their own columns with the same name ----

	@Test
	public void testCollectionImportIsRefusedIfOnlySomeNetworksHaveTheColumn() throws Exception {
		var net1 = createNetwork("File A", "File B");
		var net2 = addNetworkToCollection(net1);
		setLocalValue(net1, "File A", "original");
		var task = newTask(ImportTableDataTask.NETWORK_COLLECTION, createSourceTable());

		try {
			task.run(tm);
			fail("Expected the import to be refused");
		} catch (IllegalArgumentException e) {
			assertTrue(e.getMessage(), e.getMessage().contains("Column '" + NEW_COL + "'"));
			assertTrue(e.getMessage(), e.getMessage().contains("'Network'"));
			assertFalse(e.getMessage(), e.getMessage().contains("'Network 2'"));
		}

		assertEquals("original", getNodeValue(net1, "File A"));
		assertNull(getNodeValue(net1, "File B"));
		assertColumnAbsent(net2);
	}

	@Test
	public void testCollectionImportUpdatesColumnThatAllNetworksHave() throws Exception {
		var net1 = createNetwork("File A", "Unrelated");
		var net2 = addNetworkToCollection(net1);
		setLocalValue(net1, "File A", "original 1");
		setLocalValue(net2, "File A", "original 2");

		var task = runImport(ImportTableDataTask.NETWORK_COLLECTION);

		assertEquals("summary", getNodeValue(net1, "File A"));
		assertEquals("summary", getNodeValue(net2, "File A"));
		assertFalse(task.isNothingImported());
		verify(tm).setStatusMessage("Copied 2 rows"); // One in each network
		verify(tm, never()).showMessage(any(), anyString());
		verify(tm, never()).showMessage(any(), anyString(), anyInt());
	}

	@Test
	public void testHiddenNetworksDoNotBlockCollectionImport() throws Exception {
		var net = createNetwork("File A");
		setLocalValue(net, "File A", "original");
		// Not registered with the network manager, like the networks inside groups
		netSupport.getRootNetworkFactory().getRootNetwork(net).addSubNetwork(net.getNodeList(), List.of());

		runImport(ImportTableDataTask.NETWORK_COLLECTION);

		assertEquals("summary", getNodeValue(net, "File A"));
	}

	@Test
	public void testCollectionImportUpdatesSharedColumn() throws Exception {
		var net1 = createNetwork("File A");
		var net2 = addNetworkToCollection(net1);

		// The second time, the shared column already exists
		runImport(ImportTableDataTask.NETWORK_COLLECTION);
		runImport(ImportTableDataTask.NETWORK_COLLECTION);

		assertEquals("summary", getNodeValue(net1, "File A"));
		assertEquals("summary", getNodeValue(net2, "File A"));
	}

	// ---- helpers ----

	/** Adds another network with the same nodes to the collection. */
	private CyNetwork addNetworkToCollection(CyNetwork net) {
		var root = netSupport.getRootNetworkFactory().getRootNetwork(net);
		var net2 = root.addSubNetwork(net.getNodeList(), List.of());
		net2.getRow(net2).set(CyNetwork.NAME, "Network 2");

		for (var node : net.getNodeList())
			net2.getRow(node).set(CyNetwork.NAME, net.getRow(node).get(CyNetwork.NAME, String.class));

		netSupport.getNetworkManager().addNetwork(net2, false);

		return net2;
	}

	private void setLocalValue(CyNetwork net, String nodeName, String value) {
		var table = net.getTable(CyNode.class, CyNetwork.LOCAL_ATTRS);

		if (table.getColumn(NEW_COL) == null)
			table.createColumn(NEW_COL, String.class, false);

		for (var row : table.getAllRows()) {
			if (nodeName.equals(row.get(CyNetwork.NAME, String.class)))
				row.set(NEW_COL, value);
		}
	}

	private CyNetwork createNetwork(String... nodeNames) {
		var net = netSupport.getNetwork();
		net.getRow(net).set(CyNetwork.NAME, "Network");
		var root = netSupport.getRootNetworkFactory().getRootNetwork(net);
		root.getRow(root).set(CyNetwork.NAME, "Network Collection");

		for (var name : nodeNames) {
			var node = net.addNode();
			net.getRow(node).set(CyNetwork.NAME, name);
			net.getRow(node).set(CyRootNetwork.SHARED_NAME, name);
		}

		netSupport.getNetworkManager().addNetwork(net, false);
		when(appMgr.getCurrentNetwork()).thenReturn(net);

		return net;
	}

	/** Same content as the test04.csv file attached to CYTOSCAPE-13174. */
	private CyTable createSourceTable() {
		var table = tableSupport.getTableFactory().createTable("test04.csv", CyRootNetwork.SHARED_NAME, String.class,
				true, true);
		table.createColumn(NEW_COL, String.class, false);

		for (var key : List.of("File A", "File B", "File C", "File D", "File E", "File F", "File G"))
			table.getRow(key).set(NEW_COL, "summary");

		return table;
	}

	private ImportTableDataTask runImport(String where) throws Exception {
		return runImport(where, createSourceTable());
	}

	private ImportTableDataTask runImport(String where, CyTable sourceTable) throws Exception {
		var task = newTask(where, sourceTable);
		task.run(tm);

		return task;
	}

	private ImportTableDataTask newTask(String where, CyTable sourceTable) {
		var reader = mock(CyTableReader.class);
		when(reader.getTables()).thenReturn(new CyTable[] { sourceTable });

		var context = new TableImportContext();
		context.setTableType(TableType.NODE_ATTR);

		var task = new ImportTableDataTask(reader, context, serviceRegistrar);
		task.getWhereImportTable().setSelectedValue(where);

		return task;
	}

	/**
	 * Wraps the test04 table so that reading a row fails after the new columns have been created,
	 * so the rollback in the exception path can be tested.
	 */
	private CyTable createFailingSourceTable() {
		var realTable = createSourceTable();
		var table = mock(CyTable.class, delegatesTo(realTable));
		doThrow(new RuntimeException("Simulated failure")).when(table).getRow(any());

		return table;
	}

	private void assertExceptionRollsBack(String where) {
		var net = createNetwork("File A", "File B");

		try {
			runImport(where, createFailingSourceTable());
			fail("Expected the simulated failure to be thrown");
		} catch (Exception e) {
			assertEquals("Simulated failure", e.getMessage());
		}

		assertColumnAbsent(net);
	}

	private void assertColumnAbsent(CyNetwork net) {
		var root = netSupport.getRootNetworkFactory().getRootNetwork(net);

		assertNull(net.getDefaultNodeTable().getColumn(NEW_COL));
		assertNull(net.getTable(CyNode.class, CyNetwork.LOCAL_ATTRS).getColumn(NEW_COL));
		assertNull(root.getTable(CyNode.class, CyRootNetwork.SHARED_DEFAULT_ATTRS).getColumn(NEW_COL));
		assertNull(root.getSharedNodeTable().getColumn(NEW_COL));
		assertNull(root.getDefaultNodeTable().getColumn(NEW_COL));
	}

	private String getNodeValue(CyNetwork net, String nodeName) {
		for (var row : net.getDefaultNodeTable().getAllRows()) {
			if (nodeName.equals(row.get(CyNetwork.NAME, String.class)))
				return row.get(NEW_COL, String.class);
		}

		return null;
	}
}
