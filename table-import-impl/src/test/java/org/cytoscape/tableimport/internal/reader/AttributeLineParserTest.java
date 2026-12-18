package org.cytoscape.tableimport.internal.reader;

import static org.cytoscape.tableimport.internal.util.AttributeDataType.TYPE_FLOATING;
import static org.cytoscape.tableimport.internal.util.AttributeDataType.TYPE_INTEGER;
import static org.cytoscape.tableimport.internal.util.AttributeDataType.TYPE_LONG;
import static org.cytoscape.tableimport.internal.util.AttributeDataType.TYPE_STRING;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.cytoscape.equations.Equation;
import org.cytoscape.equations.EquationCompiler;
import org.cytoscape.model.CyColumn;
import org.cytoscape.model.CyTable;
import org.cytoscape.model.TableTestSupport;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.tableimport.internal.util.AttributeDataType;
import org.cytoscape.tableimport.internal.util.SourceColumnSemantic;
import org.junit.Before;
import org.junit.Test;

/** CYTOSCAPE-13117: values that don't fit a guessed number type. */
public class AttributeLineParserTest {

	private CyServiceRegistrar serviceRegistrar;
	private CyTable table;

	@Before
	public void setUp() {
		var compiler = mock(EquationCompiler.class);
		when(compiler.getErrorEquation(anyString(), any(), anyString())).thenAnswer(inv ->
				new Equation(inv.getArgument(0), Set.of(), Map.of(), new Object[0], new int[0], inv.getArgument(1)));
		serviceRegistrar = mock(CyServiceRegistrar.class);
		when(serviceRegistrar.getService(EquationCompiler.class)).thenReturn(compiler);
		table = new TableTestSupport().getTableFactory().createTable("t", "name", String.class, true, true);
	}

	private AttributeLineParser read(AttributeDataType[] types, String... lines) throws Exception {
		var names = new String[types.length];
		var semantics = new SourceColumnSemantic[types.length];
		names[0] = "name";
		semantics[0] = SourceColumnSemantic.KEY;
		
		for (int i = 1; i < types.length; i++) {
			names[i] = "c" + i;
			semantics[i] = SourceColumnSemantic.ATTR;
		}
		
		var mapping = new AttributeMappingParameters("test", List.of("\t"), null, 0, names, types, semantics, null, '.');
		var parser = new AttributeLineParser(mapping, serviceRegistrar);
		
		for (var line : lines)
			parser.parseAll(table, line.split("\t"));
		
		return parser;
	}

	private List<String> columnNames() {
		return table.getColumns().stream().map(CyColumn::getName).toList();
	}

	@Test
	public void testIntegerColumnWithDecimalsBecomesFloatingPoint() throws Exception {
		var parser = read(new AttributeDataType[] { TYPE_STRING, TYPE_INTEGER, TYPE_STRING },
				"a\t0\tx", "b\t0\ty", "c\t0.5\tz", "d\t2\tw");

		assertEquals(Double.class, table.getColumn("c1").getType());
		assertEquals(0.0, table.getRow("a").get("c1", Double.class), 0.0);
		assertEquals(0.5, table.getRow("c").get("c1", Double.class), 0.0);
		assertEquals(2.0, table.getRow("d").get("c1", Double.class), 0.0);
		assertEquals("y", table.getRow("b").get("c2", String.class));
		assertEquals("The column order is kept", List.of("name", "c1", "c2"), columnNames());
		
		var warnings = parser.getConversionWarnings();
		assertEquals(warnings.toString(), 1, warnings.size());
		assertTrue(warnings.get(0), warnings.get(0).contains("\"c1\""));
	}

	@Test
	public void testIntegerColumnWithLargeNumbersBecomesLong() throws Exception {
		read(new AttributeDataType[] { TYPE_STRING, TYPE_INTEGER }, "a\t1", "b\t12345678901");

		assertEquals(Long.class, table.getColumn("c1").getType());
		assertEquals(1L, (long) table.getRow("a").get("c1", Long.class));
		assertEquals(12345678901L, (long) table.getRow("b").get("c1", Long.class));
	}

	@Test
	public void testValuesThatAreNotNumbersAreReported() throws Exception {
		var parser = read(new AttributeDataType[] { TYPE_STRING, TYPE_INTEGER }, "a\t1", "b\tabc", "c\t1.5", "d\txyz");

		// Widened for 1.5, but "abc" and "xyz" are still errors, now of the new type
		assertEquals(Double.class, table.getColumn("c1").getType());
		assertTrue(table.getRow("b").getRaw("c1") instanceof Equation);
		assertEquals(Double.class, ((Equation) table.getRow("b").getRaw("c1")).getType());
		assertEquals(1.5, table.getRow("c").get("c1", Double.class), 0.0);
		
		var warnings = parser.getConversionWarnings();
		assertEquals(warnings.toString(), 2, warnings.size());
		assertTrue(warnings.get(1), warnings.get(1).startsWith("2 values in column \"c1\""));
		assertTrue(warnings.get(1), warnings.get(1).contains("\"abc\""));
	}

	@Test
	public void testFloatingPointColumnWithTextIsAnError() throws Exception {
		var parser = read(new AttributeDataType[] { TYPE_STRING, TYPE_FLOATING }, "a\t1.5", "b\t2.5x");

		// It was the text "2.5x" before, in a Double column
		assertTrue(table.getRow("b").getRaw("c1") instanceof Equation);
		assertEquals(1, parser.getConversionWarnings().size());
	}

	@Test
	public void testValuesThatFitHaveNoWarnings() throws Exception {
		var parser = read(new AttributeDataType[] { TYPE_STRING, TYPE_INTEGER, TYPE_LONG }, "a\t1\t2", "b\t\t3");

		assertEquals(Integer.class, table.getColumn("c1").getType());
		assertNull(table.getRow("b").get("c1", Integer.class));
		assertTrue(parser.getConversionWarnings().isEmpty());
	}
}
