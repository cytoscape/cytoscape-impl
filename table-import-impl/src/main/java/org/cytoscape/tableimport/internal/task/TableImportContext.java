package org.cytoscape.tableimport.internal.task;

import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import org.cytoscape.tableimport.internal.reader.AttributeMappingParameters;
import org.cytoscape.tableimport.internal.ui.TablePanelSettings;

import org.cytoscape.tableimport.internal.task.ImportTableDataTask.TableType;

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

public class TableImportContext {

	private boolean keyRequired;
	private TableType tableType;
	
	private final PropertyChangeSupport changes = new PropertyChangeSupport(this);

	// The import dialog's settings, by the mapping parameters the dialog produced or will start from
	// (CYTOSCAPE-12903). Weak, so settings for an import that was cancelled don't linger.
	private final Map<AttributeMappingParameters, TablePanelSettings> usedSettings =
			Collections.synchronizedMap(new WeakHashMap<>());
	private final Map<AttributeMappingParameters, TablePanelSettings> pendingSettings =
			Collections.synchronizedMap(new WeakHashMap<>());
	
	public TableImportContext() {
		this(true);
	}
	
	public TableImportContext(boolean keyRequired) {
		this.keyRequired = keyRequired;
	}

	public boolean isKeyRequired() {
		return keyRequired;
	}
	
	public void setKeyRequired(boolean keyRequired) {
		if (keyRequired != this.keyRequired) {
			this.keyRequired = keyRequired;
			changes.firePropertyChange("keyRequired", !keyRequired, keyRequired);
		}
	}
	
	public TableType getTableType() {
		return tableType;
	}
	
	public void setTableType(TableType tableType) {
		this.tableType = tableType;
	}
	
	/** Records the import dialog's settings that produced these mapping parameters. */
	public void setUsedSettings(AttributeMappingParameters amp, TablePanelSettings settings) {
		if (amp != null && settings != null)
			usedSettings.put(amp, settings);
	}

	/** The settings of the import dialog that produced these mapping parameters, or null if none did. */
	public TablePanelSettings getUsedSettings(AttributeMappingParameters amp) {
		return amp != null ? usedSettings.get(amp) : null;
	}

	/** Asks the import dialog that starts from these mapping parameters to set itself up this way. */
	public void setPendingSettings(AttributeMappingParameters amp, TablePanelSettings settings) {
		if (amp != null && settings != null)
			pendingSettings.put(amp, settings);
	}

	/** The settings an import dialog starting from these mapping parameters should use, once. */
	public TablePanelSettings takePendingSettings(AttributeMappingParameters amp) {
		return amp != null ? pendingSettings.remove(amp) : null;
	}

	public void addPropertyChangeListener(String propertyName, PropertyChangeListener listener) {
		changes.addPropertyChangeListener(propertyName, listener);
	}

	public void removePropertyChangeListener(String propertyName, PropertyChangeListener listener) {
		changes.removePropertyChangeListener(propertyName, listener);
	}
}
