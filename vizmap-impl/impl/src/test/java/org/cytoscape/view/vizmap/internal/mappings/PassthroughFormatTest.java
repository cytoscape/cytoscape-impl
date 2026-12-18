package org.cytoscape.view.vizmap.internal.mappings;

import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_LABEL;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_SIZE;
import static org.cytoscape.view.presentation.property.table.BasicTableVisualLexicon.COLUMN_FORMAT;
import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.cytoscape.event.CyEventHelper;
import org.cytoscape.model.CyColumn;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.model.CyRow;
import org.cytoscape.model.NetworkTestSupport;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.view.model.View;
import org.cytoscape.view.model.table.CyTableView;
import org.cytoscape.view.model.table.CyTableViewManager;
import org.cytoscape.view.presentation.property.table.CellFormat;
import org.cytoscape.view.vizmap.mappings.ValueTranslator;
import org.junit.Before;
import org.junit.Test;

/** CYTOSCAPE-12975: passthrough mappings to text properties use the column's number format. */
public class PassthroughFormatTest {

	private CyNetwork network;
	private CyRow row;
	private View<CyColumn> columnView;
	private CyServiceRegistrar registrar;

	@Before
	@SuppressWarnings("unchecked")
	public void setUp() {
		network = new NetworkTestSupport().getNetwork();
		network.getDefaultNodeTable().createColumn("score", Double.class, false);
		CyNode node = network.addNode();
		row = network.getRow(node);
		row.set("score", 4543.54618715);

		columnView = mock(View.class);
		var tableView = mock(CyTableView.class);
		when(tableView.getColumnView(network.getDefaultNodeTable().getColumn("score"))).thenReturn(columnView);
		var tableViewManager = mock(CyTableViewManager.class);
		when(tableViewManager.getTableView(network.getDefaultNodeTable())).thenReturn(tableView);
		registrar = mock(CyServiceRegistrar.class);
		when(registrar.getService(CyTableViewManager.class)).thenReturn(tableViewManager);
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	private PassthroughMappingImpl<Double, String> labelMapping(CyServiceRegistrar reg) {
		return new PassthroughMappingImpl<>("score", Double.class, NODE_LABEL,
				(ValueTranslator) new StringTranslator(), mock(CyEventHelper.class), reg);
	}

	@Test
	public void testLabelUsesColumnFormat() {
		when(columnView.getVisualProperty(COLUMN_FORMAT)).thenReturn(new CellFormat("%.2f"));
		assertEquals("4543.55", labelMapping(registrar).getMappedValue(row));
	}

	@Test
	public void testNoFormatKeepsFullValue() {
		when(columnView.getVisualProperty(COLUMN_FORMAT)).thenReturn(new CellFormat(""));
		assertEquals("4543.54618715", labelMapping(registrar).getMappedValue(row));
		assertEquals("4543.54618715", labelMapping(null).getMappedValue(row));
	}

	@Test
	public void testBadFormatKeepsFullValue() {
		when(columnView.getVisualProperty(COLUMN_FORMAT)).thenReturn(new CellFormat("%d"));
		assertEquals("4543.54618715", labelMapping(registrar).getMappedValue(row));
	}

	@Test
	public void testNumberPropertiesAreNotFormatted() {
		when(columnView.getVisualProperty(COLUMN_FORMAT)).thenReturn(new CellFormat("%.0f"));
		@SuppressWarnings({ "unchecked", "rawtypes" })
		var size = new PassthroughMappingImpl<Double, Double>("score", Double.class, NODE_SIZE,
				(ValueTranslator) new NumberTranslator<>(Double.class), mock(CyEventHelper.class), registrar);
		assertEquals(4543.54618715, size.getMappedValue(row), 0.0);
	}
}
