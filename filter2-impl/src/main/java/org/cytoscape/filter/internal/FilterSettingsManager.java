package org.cytoscape.filter.internal;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import javax.swing.SwingUtilities;

import org.cytoscape.application.CyUserLog;
import org.cytoscape.filter.internal.view.FilterPanel;
import org.cytoscape.filter.internal.view.FilterPanelController;
import org.cytoscape.filter.internal.view.TransformerPanel;
import org.cytoscape.filter.internal.view.TransformerPanelController;
import org.cytoscape.session.events.SessionAboutToBeLoadedEvent;
import org.cytoscape.session.events.SessionAboutToBeLoadedListener;
import org.cytoscape.session.events.SessionAboutToBeSavedEvent;
import org.cytoscape.session.events.SessionAboutToBeSavedListener;
import org.cytoscape.session.events.SessionLoadedEvent;
import org.cytoscape.session.events.SessionLoadedListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/*
 * #%L
 * Cytoscape Filters 2 Impl (filter2-impl)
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

public class FilterSettingsManager
		implements SessionAboutToBeSavedListener, SessionAboutToBeLoadedListener, SessionLoadedListener {

	static final Logger logger = LoggerFactory.getLogger(CyUserLog.NAME);
	static final String SESSION_NAMESPACE = "org.cytoscape.filter";
	// The Chain tab's settings; older versions read only the two JSON files and ignore this
	static final String CHAIN_SETTINGS_FILE = "chainSettings.properties";
	static final String START_WITH_FILTER = "startWithFilter";

	final FilterPanel filterPanel;
	final TransformerPanel transformerPanel;
	private FilterIO filterIo;
	
	public FilterSettingsManager(FilterPanel filterPanel, TransformerPanel transformerPanel, FilterIO filterIo) {
		this.filterPanel = filterPanel;
		this.transformerPanel = transformerPanel;
		this.filterIo = filterIo;
	}
	
	@Override
	public void handleEvent(SessionAboutToBeLoadedEvent e) {
		filterPanel.getController().reset(filterPanel);
		transformerPanel.getController().reset(transformerPanel);
		addDefaultsIfEmpty();
		setStartWith(null);
	}
	
	private void addDefaultsIfEmpty() {
		FilterPanelController filterPanelController = filterPanel.getController();
		if (filterPanelController.getElementCount() == 0) {
			filterPanelController.addNewElement("Default filter");
		}
		
		TransformerPanelController transformerPanelController = transformerPanel.getController();
		if (transformerPanelController.getElementCount() == 0) {
			transformerPanelController.addNewElement("Default chain");
		}
	}
	
	@Override
	public void handleEvent(SessionLoadedEvent event) {
		List<File> files = event.getLoadedSession().getAppFileListMap().get(SESSION_NAMESPACE);
		if (files == null) {
			return;
		}
		
		filterPanel.getController().reset(filterPanel);
		transformerPanel.getController().reset(transformerPanel);
		
		String startWith = null;
		for (File file : files) {
			try {
				if (file.getName().equals("filters.json")) {
					filterIo.readTransformers(file, filterPanel);
				} else if (file.getName().equals("filterChains.json")) {
					filterIo.readTransformers(file, transformerPanel);
				} else if (file.getName().equals(CHAIN_SETTINGS_FILE)) {
					Properties settings = new Properties();
					try (InputStream in = new FileInputStream(file)) {
						settings.load(in);
					}
					startWith = settings.getProperty(START_WITH_FILTER);
				}
			} catch (IOException e) {
				logger.error("Unexpected error", e);
			}
		}
		
		addDefaultsIfEmpty();
		// After the loop: the filters have to be there to start with one of them (CYTOSCAPE-11439)
		setStartWith(startWith);
	}

	private void setStartWith(String filterName) {
		TransformerPanelController controller = transformerPanel.getController();
		if (SwingUtilities.isEventDispatchThread())
			controller.setStartWithFilterName(filterName);
		else
			SwingUtilities.invokeLater(() -> controller.setStartWithFilterName(filterName));
	}

	@Override
	public void handleEvent(SessionAboutToBeSavedEvent event) {
		FilterPanelController filterPanelController = filterPanel.getController();
		TransformerPanelController transformerPanelController = transformerPanel.getController();
		List<File> files = new ArrayList<>();
		
		try {
			File root = File.createTempFile(SESSION_NAMESPACE, ".temp");
			root.delete();
			root.mkdir();
			root.deleteOnExit();
			
			File filtersFile = new File(root, "filters.json");
			filterIo.writeFilters(filtersFile, filterPanelController.getNamedTransformers());
			files.add(filtersFile);
			
			File filterChainsFile = new File(root, "filterChains.json");
			filterIo.writeFilters(filterChainsFile, transformerPanelController.getNamedTransformers());
			files.add(filterChainsFile);
			
			// The Chain tab's "Start with" filter (CYTOSCAPE-11439)
			String startWith = transformerPanelController.getStartWithFilterName();
			if (startWith != null) {
				Properties settings = new Properties();
				settings.setProperty(START_WITH_FILTER, startWith);
				File settingsFile = new File(root, CHAIN_SETTINGS_FILE);
				try (OutputStream out = new FileOutputStream(settingsFile)) {
					settings.store(out, null);
				}
				files.add(settingsFile);
			}
			
			for (File file : files) {
				file.deleteOnExit();
			}
			event.addAppFiles(SESSION_NAMESPACE, files);
		} catch (Exception e) {
			logger.error("Unexpected error", e);
		}
	}
}
