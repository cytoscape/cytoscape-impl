package org.cytoscape.tableimport.internal.reader;

import static org.cytoscape.tableimport.internal.util.AttributeDataType.TYPE_FLOATING;
import static org.cytoscape.tableimport.internal.util.AttributeDataType.TYPE_INTEGER;
import static org.cytoscape.tableimport.internal.util.AttributeDataType.TYPE_STRING;
import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.mock;

import org.apache.poi.ss.usermodel.Row;
import org.cytoscape.tableimport.internal.util.AttributeDataType;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.junit.After;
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
 * CYTOSCAPE-12985: numbers imported into a String column read as Excel shows them.
 */
public class ExcelAttributeSheetReaderTest {

	private XSSFWorkbook workbook;
	private Row row;
	private ExcelAttributeSheetReader reader;

	@Before
	public void setUp() {
		workbook = new XSSFWorkbook();
		Sheet sheet = workbook.createSheet();
		row = sheet.createRow(0);
		row.createCell(0).setCellValue(2017);
		row.createCell(1).setCellValue(3.5);
		row.createCell(2).setCellFormula("A1+1");

		var formatted = row.createCell(3);
		formatted.setCellValue(2017);
		var style = workbook.createCellStyle();
		style.setDataFormat(workbook.createDataFormat().getFormat("0.00"));
		formatted.setCellStyle(style);

		reader = new ExcelAttributeSheetReader(sheet, mock(AttributeMappingParameters.class), mock(CyServiceRegistrar.class));
	}

	@After
	public void tearDown() throws Exception {
		workbook.close();
	}

	@Test
	public void testIntegerAsStringHasNoDecimal() {
		assertEquals("2017", reader.formatCell(row.getCell(0), TYPE_STRING));
		assertEquals("3.5", reader.formatCell(row.getCell(1), TYPE_STRING));
	}

	@Test
	public void testFormulaAsStringIsItsValue() {
		assertEquals("2018", reader.formatCell(row.getCell(2), TYPE_STRING));
	}

	@Test
	public void testNumberFormatIsKept() {
		assertEquals("2017.00", reader.formatCell(row.getCell(3), TYPE_STRING));
	}

	@Test
	public void testNumericTypesAreUnchanged() {
		assertEquals("2017", reader.formatCell(row.getCell(0), TYPE_INTEGER));
		assertEquals("2017.0", reader.formatCell(row.getCell(0), TYPE_FLOATING));
		assertEquals("2018", reader.formatCell(row.getCell(2), TYPE_INTEGER));
	}

	@Test
	public void testDecimalsInIntegerColumnAreNotTruncated() { // CYTOSCAPE-13117
		assertEquals("3.5", reader.formatCell(row.getCell(1), TYPE_INTEGER));
		assertEquals("3.5", reader.formatCell(row.getCell(1), AttributeDataType.TYPE_LONG));
	}
}
