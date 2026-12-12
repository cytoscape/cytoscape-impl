package org.cytoscape.tableimport.internal.ui;

import java.util.List;

import org.cytoscape.tableimport.internal.util.AttributeDataType;
import org.cytoscape.tableimport.internal.util.SourceColumnSemantic;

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
 * The choices made in the table import panel, so a new panel for the same file can be set up the same
 * way: used to try an import again after it matched nothing (CYTOSCAPE-12903).
 *
 * @param delimiters the column delimiters, as {@link ImportTablePanel#checkDelimiter()} gives them
 * @param decimalSeparator the decimal separator, or null for the default
 * @param commentPrefix ignore lines that start with this
 * @param startRow the "Start import row" value
 * @param firstRowNames whether the first line holds the column names
 * @param sheetName the Excel sheet, or the file name for a text file
 * @param columnNames the column names, as shown (and maybe edited) in the preview
 * @param types each column's meaning (key, attribute, not imported, ...)
 * @param dataTypes each column's data type
 * @param listDelimiters each list column's delimiter
 * @param namespaces each column's namespace
 */
public record TablePanelSettings(
		List<String> delimiters,
		Character decimalSeparator,
		String commentPrefix,
		int startRow,
		boolean firstRowNames,
		String sheetName,
		String[] columnNames,
		SourceColumnSemantic[] types,
		AttributeDataType[] dataTypes,
		String[] listDelimiters,
		String[] namespaces
) {
}
