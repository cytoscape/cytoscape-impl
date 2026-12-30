package org.cytoscape.task.internal.export;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.File;
import java.util.Arrays;
import java.util.Collections;

import org.cytoscape.application.CyApplicationManager;
import org.cytoscape.io.CyFileFilter;
import org.cytoscape.io.write.CyWriter;
import org.cytoscape.io.write.PresentationWriterManager;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.presentation.RenderingEngine;
import org.cytoscape.view.presentation.RenderingEngineManager;
import org.cytoscape.work.TaskIterator;
import org.cytoscape.work.TaskMonitor;
import org.cytoscape.work.TunableValidator.ValidationState;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/*
 * #%L
 * Cytoscape Core Task Impl (core-task-impl)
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
 * Tests {@link ViewWriter} the way the "view export" command uses it: created without a view,
 * then the arguments are set, validated, and the task is run.
 */
public class ViewWriterCommandTest {
	
	private static final String PNG = "PNG (*.png)";
	private static final String PDF = "PDF (*.pdf)";
	
	@Rule
	public TemporaryFolder folder = new TemporaryFolder();
	
	private final PresentationWriterManager writerManager = mock(PresentationWriterManager.class);
	private final CyApplicationManager applicationManager = mock(CyApplicationManager.class);
	private final RenderingEngineManager engineManager = mock(RenderingEngineManager.class);
	private final CyServiceRegistrar serviceRegistrar = mock(CyServiceRegistrar.class);
	
	private final CyFileFilter pngFilter = mockFilter(PNG, "png");
	private final CyFileFilter pdfFilter = mockFilter(PDF, "pdf");
	
	private final CyNetworkView currentView = mock(CyNetworkView.class);
	private final CyNetworkView otherView = mock(CyNetworkView.class);
	private final CyWriter currentPngWriter = mock(CyWriter.class);
	private final CyWriter currentPdfWriter = mock(CyWriter.class);
	private final CyWriter otherPngWriter = mock(CyWriter.class);
	
	private File outputFile;
	
	@Before
	public void setUp() throws Exception {
		when(serviceRegistrar.getService(CyApplicationManager.class)).thenReturn(applicationManager);
		when(serviceRegistrar.getService(RenderingEngineManager.class)).thenReturn(engineManager);
		when(serviceRegistrar.getService(PresentationWriterManager.class)).thenReturn(writerManager);
		when(writerManager.getAvailableWriterFilters()).thenReturn(Arrays.asList(pngFilter, pdfFilter));
		
		var currentEngine = mockEngine(currentView);
		var otherEngine = mockEngine(otherView);
		
		when(writerManager.getWriter(eq(currentView), eq(currentEngine), eq(pngFilter), any(DelegatingOutputStream.class)))
				.thenReturn(currentPngWriter);
		when(writerManager.getWriter(eq(currentView), eq(currentEngine), eq(pdfFilter), any(DelegatingOutputStream.class)))
				.thenReturn(currentPdfWriter);
		when(writerManager.getWriter(eq(otherView), eq(otherEngine), eq(pngFilter), any(DelegatingOutputStream.class)))
				.thenReturn(otherPngWriter);
		
		when(applicationManager.getCurrentNetworkView()).thenReturn(currentView);
		
		outputFile = new File(folder.getRoot(), "image.png");
	}
	
	@Test
	public void testUsesCurrentViewWhenViewIsMissing() throws Exception {
		var task = createTask(PNG);
		assertValid(task);
		assertSame(currentPngWriter, runAndGetWriter(task));
	}
	
	@Test
	public void testUsesCurrentViewAndSelectedFormat() throws Exception {
		var task = createTask(PDF);
		assertValid(task);
		assertSame(currentPdfWriter, runAndGetWriter(task));
		assertEquals("image.pdf", task.getOutputFile().getName());
	}
	
	@Test
	public void testUsesCurrentViewWithoutValidation() throws Exception {
		assertSame(currentPngWriter, runAndGetWriter(createTask(PNG)));
	}
	
	@Test
	public void testUsesSpecifiedView() throws Exception {
		var task = createTask(PNG);
		task.setView(otherView);
		assertValid(task);
		assertSame(otherPngWriter, runAndGetWriter(task));
	}
	
	@Test
	public void testSpecifiedViewNotFound() {
		// The command sets null when it can't find the view. It must not export another view instead.
		var task = createTask(PNG);
		task.setView(null);
		assertInvalid(task, "network view");
	}
	
	@Test
	public void testNoCurrentView() throws Exception {
		when(applicationManager.getCurrentNetworkView()).thenReturn(null);
		
		var task = createTask(PNG);
		assertInvalid(task, "network view");
		
		try {
			runAndGetWriter(task);
			fail("The task must fail when there is no view");
		} catch (IllegalStateException e) {
			// Expected
		}
		
		assertFalse("It must not leave an empty file", outputFile.exists());
	}
	
	@Test
	public void testUnknownFormat() throws Exception {
		var task = createTask("BOGUS");
		var msg = assertInvalid(task, "BOGUS");
		assertTrue(msg, msg.contains(PNG) && msg.contains(PDF));
	}
	
	@Test
	public void testUnknownFormatIsNotTheNextDefault() throws Exception {
		createTask(PDF);
		createTask("BOGUS");
		assertEquals(PDF, new ViewWriter(serviceRegistrar).getExportFileFormat());
	}
	
	private ViewWriter createTask(String format) {
		var task = new ViewWriter(serviceRegistrar);
		task.options.setSelectedValue(format);
		task.setOutputFile(outputFile);
		
		return task;
	}
	
	/** Runs the task and returns the writer it adds to the iterator. */
	private static Object runAndGetWriter(ViewWriter task) throws Exception {
		var iterator = new TaskIterator(task);
		iterator.next().run(mock(TaskMonitor.class));
		
		var writer = iterator.next();
		iterator.next().run(mock(TaskMonitor.class)); // Close the file
		
		return writer;
	}
	
	private static void assertValid(ViewWriter task) {
		var msg = new StringBuilder();
		assertEquals(msg.toString(), ValidationState.OK, task.getValidationState(msg));
	}
	
	private static String assertInvalid(ViewWriter task, String expectedText) {
		var msg = new StringBuilder();
		assertEquals(ValidationState.INVALID, task.getValidationState(msg));
		assertTrue(msg.toString(), msg.toString().contains(expectedText));
		
		return msg.toString();
	}
	
	private static CyFileFilter mockFilter(String description, String extension) {
		var filter = mock(CyFileFilter.class);
		when(filter.getDescription()).thenReturn(description);
		when(filter.getExtensions()).thenReturn(Collections.singleton(extension));
		
		return filter;
	}
	
	private RenderingEngine<?> mockEngine(CyNetworkView view) {
		var engine = mock(RenderingEngine.class);
		when(engine.getRendererId()).thenReturn("ding");
		when(view.getRendererId()).thenReturn("ding");
		when(engineManager.getRenderingEngines(view)).thenReturn(Collections.singleton(engine));
		
		return engine;
	}
}
