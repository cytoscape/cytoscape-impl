package org.cytoscape.io.internal.write.graphics.command;

import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NETWORK_HEIGHT;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NETWORK_WIDTH;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.File;
import java.util.Collections;

import org.cytoscape.application.CyApplicationManager;
import org.cytoscape.io.internal.write.graphics.command.ExportNetworkTaskFactory.Format;
import org.cytoscape.io.write.CyWriter;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.presentation.RenderingEngine;
import org.cytoscape.view.presentation.RenderingEngineManager;
import org.cytoscape.work.TaskIterator;
import org.cytoscape.work.TaskMonitor;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/*
 * #%L
 * Cytoscape IO Impl (io-impl)
 * $Id:$
 * $HeadURL:$
 * %%
 * Copyright (C) 2026 The Cytoscape Consortium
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
 * Tests the arguments of the "view export png", "view export pdf", etc. commands.
 */
public class ExportNetworkImageCommandTest {
	
	@Rule
	public TemporaryFolder folder = new TemporaryFolder();
	
	private final CyApplicationManager applicationManager = mock(CyApplicationManager.class);
	private final RenderingEngineManager engineManager = mock(RenderingEngineManager.class);
	private final CyServiceRegistrar serviceRegistrar = mock(CyServiceRegistrar.class);
	
	private final CyNetworkView currentView = mock(CyNetworkView.class);
	private final CyNetworkView otherView = mock(CyNetworkView.class);
	private RenderingEngine<?> currentEngine;
	private RenderingEngine<?> otherEngine;
	
	@Before
	public void setUp() {
		when(serviceRegistrar.getService(CyApplicationManager.class)).thenReturn(applicationManager);
		when(serviceRegistrar.getService(RenderingEngineManager.class)).thenReturn(engineManager);
		
		currentEngine = mockEngine(currentView);
		otherEngine = mockEngine(otherView);
		
		when(applicationManager.getCurrentNetworkView()).thenReturn(currentView);
	}
	
	@Test
	public void testUsesCurrentViewWhenViewIsMissing() throws Exception {
		for (var format : Format.values()) {
			var file = getFile(format);
			var iterator = createTaskIterator(format);
			var task = (AbstractExportNetworkImageTask) iterator.next();
			task.tunables.outputFile = file;
			task.run(mock(TaskMonitor.class));
			
			assertTrue(format.name(), iterator.next() instanceof CyWriter);
			iterator.next().run(mock(TaskMonitor.class)); // Close the file
			assertTrue(format.name(), file.exists());
		}
		
		verify(currentEngine, atLeastOnce()).getViewModel();
	}
	
	@Test
	public void testUsesSpecifiedView() throws Exception {
		var iterator = createTaskIterator(Format.PNG);
		var task = (AbstractExportNetworkImageTask) iterator.next();
		task.tunables.outputFile = getFile(Format.PNG);
		task.tunables.setView(otherView);
		task.run(mock(TaskMonitor.class));
		iterator.next();
		iterator.next().run(mock(TaskMonitor.class)); // Close the file
		
		verify(otherEngine, atLeastOnce()).getViewModel();
		verify(currentEngine, never()).getViewModel();
	}
	
	@Test
	public void testSpecifiedViewNotFound() {
		// The command sets null when it can't find the view. It must not export another view instead.
		for (var format : Format.values()) {
			var task = createTask(format);
			task.tunables.outputFile = getFile(format);
			task.tunables.setView(null);
			assertFails(task, "network view");
			assertFalse("It must not leave an empty file", getFile(format).exists());
		}
	}
	
	@Test
	public void testNoCurrentView() {
		when(applicationManager.getCurrentNetworkView()).thenReturn(null);
		
		for (var format : Format.values()) {
			var task = createTask(format);
			task.tunables.outputFile = getFile(format);
			assertFails(task, "network view");
			assertFalse("It must not leave an empty file", getFile(format).exists());
		}
	}
	
	@Test
	public void testNoOutputFile() {
		assertFails(createTask(Format.PNG), "output file");
	}
	
	private TaskIterator createTaskIterator(Format format) {
		return new ExportNetworkTaskFactory(serviceRegistrar, format).createTaskIterator();
	}
	
	private AbstractExportNetworkImageTask createTask(Format format) {
		return (AbstractExportNetworkImageTask) createTaskIterator(format).next();
	}
	
	private File getFile(Format format) {
		return new File(folder.getRoot(), "image." + format.nameLower());
	}
	
	private static void assertFails(AbstractExportNetworkImageTask task, String expectedText) {
		var e = assertThrows(IllegalArgumentException.class, () -> task.run(mock(TaskMonitor.class)));
		assertTrue(e.getMessage(), e.getMessage().contains(expectedText));
	}
	
	@SuppressWarnings({ "rawtypes", "unchecked" })
	private RenderingEngine<?> mockEngine(CyNetworkView view) {
		RenderingEngine engine = mock(RenderingEngine.class);
		when(engine.getRendererId()).thenReturn("ding");
		when(engine.getViewModel()).thenReturn(view);
		when(view.getRendererId()).thenReturn("ding");
		when(view.getVisualProperty(NETWORK_WIDTH)).thenReturn(550.0);
		when(view.getVisualProperty(NETWORK_HEIGHT)).thenReturn(400.0);
		when(engineManager.getRenderingEngines(view)).thenReturn(Collections.singleton(engine));
		
		return engine;
	}
}
