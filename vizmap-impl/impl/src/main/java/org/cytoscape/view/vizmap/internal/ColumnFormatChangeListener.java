package org.cytoscape.view.vizmap.internal;

import java.util.HashSet;
import java.util.Set;

import org.cytoscape.model.CyColumn;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.model.CyNetworkViewManager;
import org.cytoscape.view.model.VisualProperty;
import org.cytoscape.model.CyTable;
import org.cytoscape.view.model.events.TableViewAddedEvent;
import org.cytoscape.view.model.events.TableViewAddedListener;
import org.cytoscape.view.model.events.TableViewChangedEvent;
import org.cytoscape.view.model.events.TableViewChangedListener;
import org.cytoscape.view.model.events.ViewChangeRecord;
import org.cytoscape.view.presentation.property.table.BasicTableVisualLexicon;
import org.cytoscape.view.vizmap.VisualMappingManager;
import org.cytoscape.view.vizmap.VisualStyle;
import org.cytoscape.view.vizmap.mappings.PassthroughMapping;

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

/**
 * Passthrough mappings show floating point columns in text properties (such as labels) with the
 * column's number format. When a column's format changes, this re-applies the styles that have
 * such a mapping for that column, so the network views show the new format. It does the same when a
 * table view with formatted columns is added, as happens after the network views when a session
 * is opened (CYTOSCAPE-12975).
 */
public class ColumnFormatChangeListener implements TableViewChangedListener, TableViewAddedListener {

	private final CyServiceRegistrar serviceRegistrar;

	public ColumnFormatChangeListener(CyServiceRegistrar serviceRegistrar) {
		this.serviceRegistrar = serviceRegistrar;
	}

	@Override
	public void handleEvent(TableViewChangedEvent<?> e) {
		var table = e.getSource().getModel();
		Set<String> columns = new HashSet<>();

		for (ViewChangeRecord<?> record : e.getPayloadCollection()) {
			if (record.getVisualProperty() == BasicTableVisualLexicon.COLUMN_FORMAT
					&& record.getView().getModel() instanceof CyColumn column)
				columns.add(column.getName());
		}

		refresh(table, columns);
	}

	@Override
	public void handleEvent(TableViewAddedEvent e) {
		var tableView = e.getTableView();
		Set<String> columns = new HashSet<>();

		for (var columnView : tableView.getColumnViews()) {
			var format = columnView.getVisualProperty(BasicTableVisualLexicon.COLUMN_FORMAT);

			if (format != null && format.getFormat() != null && !format.getFormat().isBlank())
				columns.add(columnView.getModel().getName());
		}

		refresh(tableView.getModel(), columns);
	}

	private void refresh(CyTable table, Set<String> columns) {
		if (columns.isEmpty())
			return;

		var viewManager = serviceRegistrar.getService(CyNetworkViewManager.class);
		var vmm = serviceRegistrar.getService(VisualMappingManager.class);

		for (CyNetworkView view : viewManager.getNetworkViewSet()) {
			var network = view.getModel();

			if (network.getDefaultNodeTable() != table && network.getDefaultEdgeTable() != table
					&& network.getDefaultNetworkTable() != table)
				continue;

			var style = vmm.getVisualStyle(view);

			if (style != null && hasFormattedPassthrough(style, columns)) {
				style.apply(view);
				view.updateView();
			}
		}
	}

	private static boolean hasFormattedPassthrough(VisualStyle style, Set<String> columns) {
		for (var mapping : style.getAllVisualMappingFunctions()) {
			VisualProperty<?> vp = mapping.getVisualProperty();

			if (mapping instanceof PassthroughMapping && vp.getRange().getType() == String.class
					&& columns.contains(mapping.getMappingColumnName()))
				return true;
		}

		return false;
	}
}
