package org.cytoscape.tableimport.internal.reader;

import static org.cytoscape.tableimport.internal.util.AttributeDataType.TYPE_STRING;
import static org.cytoscape.tableimport.internal.util.SourceColumnSemantic.SOURCE;
import static org.cytoscape.tableimport.internal.util.SourceColumnSemantic.SOURCE_ATTR;
import static org.cytoscape.tableimport.internal.util.SourceColumnSemantic.TARGET;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.model.NetworkTestSupport;
import org.cytoscape.model.subnetwork.CySubNetwork;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.session.CyNetworkNaming;
import org.cytoscape.tableimport.internal.util.AttributeDataType;
import org.cytoscape.tableimport.internal.util.SourceColumnSemantic;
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
 * CYTOSCAPE-13163: a comma-separated network file can quote a field that contains a comma.
 */
public class NetworkTableReaderTest {

	private static final String[] NAMES = { "name", "description", "type" };

	private CyNetwork read(String text, List<String> delimiters, SourceColumnSemantic[] types, Integer target)
			throws Exception {
		var dataTypes = new AttributeDataType[] { TYPE_STRING, TYPE_STRING, TYPE_STRING };
		var mapping = new NetworkTableMappingParameters("graph.csv", delimiters, new String[3], NAMES, dataTypes,
				types, null, 0, target, -1, "pp", 1, null, '.');
		var net = new NetworkTestSupport().getNetwork();
		Map<Object, CyNode> nMap = new HashMap<>();
		var registrar = mock(CyServiceRegistrar.class);
		var naming = mock(CyNetworkNaming.class);
		when(naming.getSuggestedNetworkTitle(anyString())).thenReturn("graph.csv");
		when(registrar.getService(CyNetworkNaming.class)).thenReturn(naming);
		var reader = new NetworkTableReader("graph.csv",
				new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), mapping, nMap,
				((CySubNetwork) net).getRootNetwork(), registrar);
		reader.setNetwork(net);
		reader.readTable(null);
		return net;
	}

	/** Each node's name mapped to its description and type. */
	private static Map<String, List<String>> nodes(CyNetwork net) {
		var result = new TreeMap<String, List<String>>();
		for (var node : net.getNodeList()) {
			var row = net.getRow(node);
			result.put(row.get(CyNetwork.NAME, String.class), java.util.Arrays.asList(
					row.get("description", String.class), row.get("type", String.class)));
		}
		return result;
	}

	private static final SourceColumnSemantic[] NODE_ATTRS = { SOURCE, SOURCE_ATTR, SOURCE_ATTR };

	@Test
	public void testQuotedCommaStaysInItsField() throws Exception {
		// The file attached to the ticket
		var net = read("name,description,type\nA,\"This is, node A\",int\nB,\"This is, node B\",int\n",
				List.of(","), NODE_ATTRS, -1);

		var nodes = nodes(net);
		assertEquals(List.of("This is, node A", "int"), nodes.get("A"));
		assertEquals(List.of("This is, node B", "int"), nodes.get("B"));
		assertEquals(2, nodes.size());
	}

	@Test
	public void testBlankLinesAndTrailingEmptyFields() throws Exception {
		// A target column that's empty at the end of a row adds no target node, as before
		var types = new SourceColumnSemantic[] { SOURCE, SOURCE_ATTR, TARGET };
		var net = read("name,description,type\nA,first,B\n\nC,\"third, with comma\",\n", List.of(","), types, 2);

		var nodes = nodes(net);
		assertEquals(3, nodes.size());  // A, B and C: no node named ""
		assertEquals("third, with comma", nodes.get("C").get(0));
		assertEquals(1, net.getEdgeCount());
	}

	@Test
	public void testOtherDelimitersAreUnchanged() throws Exception {
		var net = read("name\tdescription\ttype\nA\t\"quoted\"\tint\n", List.of("\t"), NODE_ATTRS, -1);

		// Tab-separated files aren't read as CSV, so quotes are kept as they were
		assertEquals(List.of("\"quoted\"", "int"), nodes(net).get("A"));
	}

	@Test
	public void testTrimTrailingEmpty() {
		assertArrayEquals(new String[] { "a" }, NetworkTableReader.trimTrailingEmpty(new String[] { "a", "", "" }));
		assertArrayEquals(new String[] { "a", "", "b" }, NetworkTableReader.trimTrailingEmpty(new String[] { "a", "", "b" }));
		assertArrayEquals(new String[0], NetworkTableReader.trimTrailingEmpty(new String[] { "" }));
	}
}
