package org.cytoscape.tableimport.internal.reader;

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


import static org.cytoscape.tableimport.internal.util.AttributeDataType.TYPE_FLOATING;
import static org.cytoscape.tableimport.internal.util.AttributeDataType.TYPE_INTEGER;
import static org.cytoscape.tableimport.internal.util.AttributeDataType.TYPE_LONG;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.cytoscape.equations.Equation;
import org.cytoscape.model.CyColumn;
import org.cytoscape.model.CyRow;
import org.cytoscape.model.CyTable;
import org.cytoscape.model.SUIDFactory;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.tableimport.internal.util.AttributeDataType;
import org.cytoscape.tableimport.internal.util.SourceColumnSemantic;

/**
 * Take a line of data, analyze it, and map to CyAttributes.
 */
public class AttributeLineParser extends AbstractLineParser {
	
	private final AttributeMappingParameters mapping;
	private final Map<String, Object> invalid = new HashMap<>();
	
	/**
	 * The type of each column, which starts as the mapping's type and can become a wider number type
	 * while the table is read. The mapping's array is not changed, because it may belong to the UI.
	 */
	private AttributeDataType[] dataTypes;
	/** Columns that were given a wider number type, by name: the type they had. */
	private final Map<String, AttributeDataType> widenedColumns = new LinkedHashMap<>();
	/** Values that could not be converted to their column's type, by column name. */
	private final Map<String, ConversionErrors> conversionErrors = new LinkedHashMap<>();
	
	private static class ConversionErrors {
		int count;
		String firstValue;
		Object firstKey;
	}

	public AttributeLineParser(final AttributeMappingParameters mapping, final CyServiceRegistrar serviceRegistrar) {
		super(serviceRegistrar);
		this.mapping = mapping;
	}
	
	private AttributeDataType getDataType(int index) {
		if (dataTypes == null)
			dataTypes = mapping.getDataTypes().clone();
		
		return dataTypes[index];
	}

	/**
	 * Import everything regardless associated nodes/edges exist or not.
	 * @param parts entries in a line.
	 */
	public void parseAll(final CyTable table, final String[] parts) {
		// Get key
		final Object primaryKey;
		final int partsLen = parts.length;
		final int keyIndex = mapping.getKeyIndex();
		
		if (keyIndex >= 0) {
			if(keyIndex < partsLen) {
				final AttributeDataType typeKey = mapping.getDataTypes()[keyIndex];
				
				String part = "";
				if(parts[keyIndex] != null) {
					part = parts[keyIndex].trim();
				}

				switch (typeKey) {
				case TYPE_BOOLEAN:
					primaryKey = Boolean.valueOf(part);
					break;
				case TYPE_INTEGER:
					primaryKey = Integer.valueOf(part);
					break;
				case TYPE_LONG:
					primaryKey = Long.valueOf(part);
					break;
				case TYPE_FLOATING:
					primaryKey = Double.valueOf(part);
					break;
				default:
					primaryKey = part;
				}

			} else {
				primaryKey = null;
			}
		} else { // Not importing a key column, so the table must have the default SUID one
			if (!table.getPrimaryKey().getName().equals(CyTable.SUID))
				throw new RuntimeException("When not importing a primary key columnm, the primary key must be the default 'SUID'");
			if (table.getPrimaryKey().getType() != Long.class)
				throw new RuntimeException("The type of the primary key column 'SUID' must be Long");
			
			primaryKey = SUIDFactory.getNextSUID();
		}

		if(primaryKey != null) {
			if (keyIndex >= 0 && partsLen == 1) {
				table.getRow(parts[0]);
			} else {
				final SourceColumnSemantic[] types = mapping.getTypes();

				for (int i = 0; i < partsLen; i++) {
					if (i != keyIndex && types[i] != SourceColumnSemantic.NONE) {
						if (parts[i] == null)
							continue;
						else
							mapAttribute(table, primaryKey, parts[i].trim(), i);
					}
				}
			}
		}
	}

	/**
	 * Based on the attribute types, map the entry to CyAttributes.<br>
	 */
	private void mapAttribute(final CyTable table, final Object key, final String entry, final int index) {
		final AttributeDataType type = getDataType(index);

		try {
			if (type.isList()) {
				final String[] delimiters = mapping.getListDelimiters();
				String delimiter = delimiters != null && delimiters.length > index ?
						delimiters[index] : AbstractMappingParameters.DEF_LIST_DELIMITER;
						
				if (delimiter == null || delimiter.isEmpty())
					delimiter = AbstractMappingParameters.DEF_LIST_DELIMITER;
				
				Object value = parse(entry, type, delimiter, mapping.getDecimalSeparator());
				setListAttribute(table, type, key, mapping.getAttributeNames()[index], value);
			} else {
				setAttribute(table, type, key, mapping.getAttributeNames()[index], entry, index);
			}
		} catch (Exception e) {
			invalid.put(key.toString(), entry);
		}
	}

	private void setAttribute(final CyTable tbl, AttributeDataType type, final Object key,
			final String attrName, final String attrValue, final int index) {
		if (tbl.getColumn(attrName) == null)
			tbl.createColumn(attrName, type.getType(), false);

		Object value = parse(attrValue, type, null, mapping.getDecimalSeparator());
		
		if (value instanceof Equation) {
			// The type may have been guessed from the first rows only, so if the value is a number
			// that only fits a wider type, change the column's type instead of storing an error (CYTOSCAPE-13117)
			var widerType = getWiderNumberType(type, attrValue);
			
			if (widerType != null) {
				widenColumn(tbl, attrName, index, widerType);
				type = widerType;
				value = parse(attrValue, type, null, mapping.getDecimalSeparator());
			}
		}
		
		if (value instanceof Equation)
			addConversionError(attrName, key, attrValue);
		
		final CyRow row = tbl.getRow(key);
		row.set(attrName, value);
	}
	
	/**
	 * Returns the narrowest number type wider than the passed one that the value can be parsed as,
	 * or null if there is none.
	 */
	private AttributeDataType getWiderNumberType(AttributeDataType type, String value) {
		if (type == TYPE_INTEGER && isValid(value, TYPE_LONG))
			return TYPE_LONG;
		if ((type == TYPE_INTEGER || type == TYPE_LONG) && isValid(value, TYPE_FLOATING))
			return TYPE_FLOATING;
		
		return null;
	}
	
	private boolean isValid(String value, AttributeDataType type) {
		var v = parse(value, type, null, mapping.getDecimalSeparator());
		
		return v != null && type.getType().isInstance(v);
	}
	
	/**
	 * Changes the type of a column to the passed number type, converting the values read so far.
	 * As a column's type can't be changed, the column is created again; the columns after it are too,
	 * so the columns keep their order.
	 */
	private void widenColumn(CyTable tbl, String attrName, int index, AttributeDataType newType) {
		var oldType = getDataType(index);
		widenedColumns.putIfAbsent(attrName, oldType);
		dataTypes[index] = newType;
		conversionErrors.remove(attrName); // Counted again below
		
		var columns = new ArrayList<CyColumn>(tbl.getColumns());
		var pk = tbl.getPrimaryKey();
		int start = columns.indexOf(tbl.getColumn(attrName));
		var rows = tbl.getAllRows();
		
		for (var col : columns.subList(start, columns.size())) {
			if (col == pk)
				continue;
			
			var name = col.getName();
			var values = new LinkedHashMap<Object, Object>();
			
			for (var row : rows) {
				var v = row.getRaw(name);
				
				if (v != null)
					values.put(row.getRaw(pk.getName()), v);
			}
			
			tbl.deleteColumn(name);
			
			if (name.equals(attrName))
				tbl.createColumn(name, newType.getType(), false);
			else if (col.getType() == List.class)
				tbl.createListColumn(name, col.getListElementType(), col.isImmutable());
			else
				tbl.createColumn(name, col.getType(), col.isImmutable(), col.getDefaultValue());
			
			for (var entry : values.entrySet()) {
				var v = entry.getValue();
				
				if (name.equals(attrName)) {
					var text = v instanceof Equation eq ? getInvalidValue(eq) : v.toString();
					v = parse(text, newType, null, mapping.getDecimalSeparator());
					
					if (v instanceof Equation)
						addConversionError(name, entry.getKey(), text);
				}
				
				tbl.getRow(entry.getKey()).set(name, v);
			}
		}
	}
	
	/** Returns the value an error equation was made from: see createInvalidNumberEquation(). */
	private static String getInvalidValue(Equation eq) {
		var text = eq.toString();
		
		if (text.startsWith("=\"") && text.endsWith("\"") && text.length() >= 3)
			return text.substring(2, text.length() - 1);
		
		return text;
	}
	
	private void addConversionError(String attrName, Object key, String value) {
		var errors = conversionErrors.computeIfAbsent(attrName, k -> new ConversionErrors());
		
		if (errors.count++ == 0) {
			errors.firstValue = value;
			errors.firstKey = key;
		}
	}
	
	/**
	 * Returns messages for the user about the columns whose type was changed while importing,
	 * and the values that could not be converted to their column's type.
	 */
	public List<String> getConversionWarnings() {
		var warnings = new ArrayList<String>();
		
		widenedColumns.forEach((name, oldType) -> {
			int i = List.of(mapping.getAttributeNames()).indexOf(name);
			var newType = i >= 0 ? getDataType(i) : null;
			
			if (newType != null)
				warnings.add("Column \"" + name + "\" was imported as " + newType.getDescription() + ", not "
						+ oldType.getDescription() + ", because it has values that are not "
						+ oldType.getDescription() + " numbers.");
		});
		
		conversionErrors.forEach((name, errors) -> {
			warnings.add(errors.count + (errors.count == 1 ? " value" : " values") + " in column \"" + name
					+ "\" could not be converted to the column's type and " + (errors.count == 1 ? "was imported as an error" : "were imported as errors")
					+ " (for example \"" + errors.firstValue + "\" for key \"" + errors.firstKey
					+ "\").");
		});
		
		return warnings;
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	private void setListAttribute(final CyTable tbl, final AttributeDataType type, final Object key,
			final String attributeName, Object value) {
		if (tbl.getColumn(attributeName) == null)
			tbl.createListColumn(attributeName, type.getListType(), false);
		
		final CyRow row = tbl.getRow(key);
		
		if (value instanceof List) {
			// In case of list, do not overwrite the attribute. Get the existing list, and add it to the list.
			List<?> curList = row.getList(attributeName, type.getListType());

			if (curList == null)
				curList = new ArrayList<>();
			
			curList.addAll((List)value);
			value = curList;
		}
		
		row.set(attributeName, value);
	}

	protected Map<String, Object> getInvalidMap() {
		return invalid;
	}
}
