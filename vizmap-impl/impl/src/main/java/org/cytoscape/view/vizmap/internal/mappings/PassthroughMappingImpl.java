package org.cytoscape.view.vizmap.internal.mappings;

import java.util.IllegalFormatException;

import org.cytoscape.event.CyEventHelper;
import org.cytoscape.model.CyColumn;
import org.cytoscape.model.CyRow;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.view.model.VisualProperty;
import org.cytoscape.view.model.table.CyTableViewManager;
import org.cytoscape.view.presentation.property.table.BasicTableVisualLexicon;
import org.cytoscape.view.vizmap.mappings.AbstractVisualMappingFunction;
import org.cytoscape.view.vizmap.mappings.PassthroughMapping;
import org.cytoscape.view.vizmap.mappings.ValueTranslator;

/*
 * #%L
 * Cytoscape VizMap Impl (vizmap-impl)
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

public class PassthroughMappingImpl<K, V> extends AbstractVisualMappingFunction<K, V> implements
		PassthroughMapping<K, V> {

	private final ValueTranslator<K, V> translator;
	private final CyServiceRegistrar serviceRegistrar;

	/**
	 * dataType is the type of the _attribute_ !! currently we force that to be
	 * the same as the VisualProperty;
	 * FIXME: allow different once? but how to coerce?
	 */
	public PassthroughMappingImpl(final String columnName, final Class<K> columnType, final VisualProperty<V> vp,
			final ValueTranslator<K, V> translator, final CyEventHelper eventHelper) {
		this(columnName, columnType, vp, translator, eventHelper, null);
	}

	/**
	 * @param serviceRegistrar used to find the column's number format in the table view, so that
	 *        text properties show numbers the way the table does; may be null
	 */
	public PassthroughMappingImpl(final String columnName, final Class<K> columnType, final VisualProperty<V> vp,
			final ValueTranslator<K, V> translator, final CyEventHelper eventHelper,
			final CyServiceRegistrar serviceRegistrar) {
		super(columnName, columnType, vp, eventHelper);
		this.translator = translator;
		this.serviceRegistrar = serviceRegistrar;
	}

	@Override
	@SuppressWarnings("unchecked")
	public V getMappedValue(final CyRow row) {
		if (row == null || !row.isSet(columnName))
			return null;

		K tableValue = null;
		final CyColumn column = row.getTable().getColumn(columnName);
		
		if (column != null) {
			// Always try to find the data type from the current table/column first
			final Class<?> columnClass = column.getType();
	
			try {
				tableValue = (K) row.get(columnName, columnClass);
			} catch (ClassCastException cce) {
				// Invalid
				return null;
			}
			
			Object value = null;
			String formatted = format(row, column, tableValue);
			
			if (formatted != null)
				value = formatted;
			else
				value = translator.translate(tableValue);
			
			if (value instanceof String) {
				try {
					value = vp.parseSerializableString((String) value);
				} catch(Exception e) {
					return null;
				}
			}
			
			if (value != null) {
				try {
					return (V) value;
				} catch (ClassCastException cce) {
				}
			}
		}
		
		return null;
	}
	
	/**
	 * Formats a floating point value for a text property (such as a label) with the column's number
	 * format, as the table shows it (CYTOSCAPE-12975).
	 * 
	 * @return the formatted value, or null if the value isn't formatted
	 */
	private String format(CyRow row, CyColumn column, Object tableValue) {
		if (serviceRegistrar == null || !(tableValue instanceof Double) || vp.getRange().getType() != String.class)
			return null;
		
		var tableViewManager = serviceRegistrar.getService(CyTableViewManager.class);
		var tableView = tableViewManager != null ? tableViewManager.getTableView(row.getTable()) : null;
		var columnView = tableView != null ? tableView.getColumnView(column) : null;
		
		if (columnView == null)
			return null;
		
		var format = columnView.getVisualProperty(BasicTableVisualLexicon.COLUMN_FORMAT);
		var formatStr = format != null ? format.getFormat() : null;
		
		if (formatStr == null || formatStr.isBlank())
			return null;
		
		try {
			return String.format(formatStr, tableValue);
		} catch (IllegalFormatException e) {
			return null;
		}
	}
	
	@Override
	public String toString() {
		return PassthroughMapping.PASSTHROUGH;
	}
}