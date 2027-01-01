package org.cytoscape.task.internal.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.cytoscape.application.CyApplicationManager;
import org.cytoscape.ding.NetworkViewTestSupport;
import org.cytoscape.event.CyEventHelper;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNetworkManager;
import org.cytoscape.model.NetworkTestSupport;
import org.cytoscape.model.subnetwork.CyRootNetworkManager;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.task.internal.network.RegisterNetworkTask;
import org.cytoscape.view.layout.CyLayoutAlgorithmManager;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.model.CyNetworkViewFactory;
import org.cytoscape.view.model.CyNetworkViewManager;
import org.cytoscape.view.model.View;
import org.cytoscape.view.presentation.RenderingEngineManager;
import org.cytoscape.view.vizmap.VisualMappingManager;
import org.cytoscape.view.vizmap.VisualStyle;
import org.cytoscape.work.TaskIterator;
import org.cytoscape.work.TaskMonitor;
import org.cytoscape.work.json.JSONResult;
import org.cytoscape.work.undo.UndoSupport;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

/*
 * #%L
 * Cytoscape Core Task Impl (core-task-impl)
 * $Id:$
 * $HeadURL:$
 * %%
 * Copyright (C) 2006 - 2027 The Cytoscape Consortium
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

public class CreateNetworkViewTaskTest {
	
	private final NetworkTestSupport support = new NetworkTestSupport();
	private final NetworkViewTestSupport viewSupport = new NetworkViewTestSupport();
	private CyNetworkViewFactory viewFactory = viewSupport.getNetworkViewFactory();
	private final CyRootNetworkManager rootNetManager = support.getRootNetworkFactory();

	@Mock private CyNetworkViewManager netViewManager;
	@Mock private CyNetworkManager netManager;
	@Mock private RenderingEngineManager renderingEngineManager;
	@Mock private UndoSupport undoSupport;
	@Mock private TaskMonitor tm;
	@Mock private CyEventHelper eventHelper;
	@Mock private VisualMappingManager vmManager;
	@Mock private CyApplicationManager appManager;
	@Mock private VisualStyle defStyle;
	@Mock private CyServiceRegistrar serviceRegistrar;
	@Mock private CyLayoutAlgorithmManager layoutManager;

	@Before
	public void setUp() throws Exception {
		MockitoAnnotations.initMocks(this);
		
		when(vmManager.getDefaultVisualStyle()).thenReturn(defStyle);
		when(vmManager.getVisualStyle(any(CyNetworkView.class))).thenReturn(defStyle);
		
		when(renderingEngineManager.getRenderingEngines(any(View.class))).thenReturn(Collections.EMPTY_LIST);
		
		when(serviceRegistrar.getService(UndoSupport.class)).thenReturn(undoSupport);
		when(serviceRegistrar.getService(CyEventHelper.class)).thenReturn(eventHelper);
		when(serviceRegistrar.getService(RenderingEngineManager.class)).thenReturn(renderingEngineManager);
		when(serviceRegistrar.getService(VisualMappingManager.class)).thenReturn(vmManager);
		when(serviceRegistrar.getService(CyApplicationManager.class)).thenReturn(appManager);
		when(serviceRegistrar.getService(CyNetworkViewManager.class)).thenReturn(netViewManager);
		when(serviceRegistrar.getService(CyRootNetworkManager.class)).thenReturn(rootNetManager);
		when(serviceRegistrar.getService(CyNetworkManager.class)).thenReturn(netManager);
	}
	
	@Test
	public void testCreateNetworkViewTask() throws Exception {
		Set<CyNetwork> networks = new HashSet<>();
		networks.add(support.getNetwork());
		var task = new CreateNetworkViewTask(networks, viewFactory, netManager, null, appManager, serviceRegistrar);

		task.setTaskIterator(new TaskIterator(task));
		task.run(tm);
		verify(netViewManager, times(1)).addNetworkView(any(CyNetworkView.class), eq(false));
	}

	@Test
	public void testShouldCreateMultipleViewsPerNetwork() throws Exception {
		Set<CyNetwork> networks = new HashSet<>();
		CyNetworkView view = viewSupport.getNetworkView();
		networks.add(support.getNetwork());
		networks.add(view.getModel());
		when(netViewManager.getNetworkViews(view.getModel())).thenReturn(Arrays.asList(new CyNetworkView[]{ view }));
		
		var task = new CreateNetworkViewTask(networks, viewFactory, netManager, null, appManager, serviceRegistrar);

		task.setTaskIterator(new TaskIterator(task));
		task.run(tm);
		verify(netViewManager, times(2)).addNetworkView(any(CyNetworkView.class), eq(false));
		verify(vmManager, times(2)).setVisualStyle(eq(defStyle), any(CyNetworkView.class));
	}

	@Test
	public void testReturnsExistingView() throws Exception {
		var view = mockExistingViews(1).get(0);
		var registerTask = runAndGetRegisterTask(List.of(view.getModel()), layoutManager);
		
		assertExistingViewRegistered(view, registerTask);
		assertEquals("[" + json(view) + "]", ((JSONResult) registerTask.getResults(JSONResult.class)).getJSON());
	}
	
	@Test
	public void testReturnsExistingViewWhenNoLayoutManager() throws Exception {
		var view = mockExistingViews(1).get(0);
		var registerTask = runAndGetRegisterTask(List.of(view.getModel()), null);
		
		assertExistingViewRegistered(view, registerTask);
		assertEquals(json(view), ((JSONResult) registerTask.getResults(JSONResult.class)).getJSON());
	}
	
	@Test
	public void testKeepsCurrentViewWhenNetworkHasSeveralViews() throws Exception {
		var currentView = mockExistingViews(2).get(1);
		when(appManager.getCurrentNetworkView()).thenReturn(currentView);
		
		var registerTask = runAndGetRegisterTask(List.of(currentView.getModel()), layoutManager);
		
		assertExistingViewRegistered(currentView, registerTask);
	}
	
	@Test
	public void testRegistersOnlyNewViewsWhenSomeNetworksHaveViews() throws Exception {
		var existingView = mockExistingViews(1).get(0);
		var newNet = support.getNetwork();
		
		for (var layoutMgr : new CyLayoutAlgorithmManager[] { layoutManager, null }) {
			var registerTask = runAndGetRegisterTask(List.of(existingView.getModel(), newNet), layoutMgr);
			var views = (List<?>) registerTask.getResults(List.class);
			
			assertEquals(1, views.size());
			assertEquals(newNet, ((CyNetworkView) views.get(0)).getModel());
		}
		
		verify(appManager, never()).setCurrentNetworkView(existingView);
	}
	
	@Test
	public void testNoNetworks() throws Exception {
		for (var layoutMgr : new CyLayoutAlgorithmManager[] { layoutManager, null }) {
			var task = new CreateNetworkViewTask(List.of(), viewFactory, netManager, layoutMgr, appManager, serviceRegistrar);
			var iterator = new TaskIterator(task);
			iterator.next().run(tm);
			assertFalse(iterator.hasNext());
		}
	}
	
	private List<CyNetworkView> mockExistingViews(int count) {
		var net = support.getNetwork();
		var views = new CyNetworkView[count];
		
		for (int i = 0; i < count; i++) {
			views[i] = mock(CyNetworkView.class);
			when(views[i].getModel()).thenReturn(net);
			when(views[i].getSUID()).thenReturn(1000L + i);
		}
		
		when(netViewManager.viewExists(net)).thenReturn(true);
		when(netViewManager.getNetworkViews(net)).thenReturn(Arrays.asList(views));
		
		return List.of(views);
	}
	
	/** Runs the task and then the RegisterNetworkTask it inserts, which is the one that gives results to commands. */
	private RegisterNetworkTask runAndGetRegisterTask(List<CyNetwork> networks, CyLayoutAlgorithmManager layoutMgr)
			throws Exception {
		var task = new CreateNetworkViewTask(networks, viewFactory, netManager, layoutMgr, appManager, serviceRegistrar);
		var iterator = new TaskIterator(task);
		iterator.next().run(tm);
		
		var registerTask = (RegisterNetworkTask) iterator.next();
		registerTask.run(tm);
		
		return registerTask;
	}
	
	private void assertExistingViewRegistered(CyNetworkView view, RegisterNetworkTask registerTask) {
		assertEquals(List.of(view), registerTask.getResults(List.class));
		assertEquals(view, registerTask.getResults(CyNetworkView.class));
		verify(appManager).setCurrentNetworkView(view);
		
		// Adding the view again would notify listeners that may change its style or layout (e.g. BioPAX)
		verify(netViewManager, never()).addNetworkView(any(CyNetworkView.class), any(Boolean.class));
		// The existing view must keep its style
		verify(vmManager, never()).setVisualStyle(any(VisualStyle.class), any(CyNetworkView.class));
		verify(defStyle, never()).apply(any(CyNetworkView.class));
	}
	
	private static String json(CyNetworkView view) {
		return "{\"network\":" + view.getModel().getSUID() + ",\"view\":" + view.getSUID() + "}";
	}
}
