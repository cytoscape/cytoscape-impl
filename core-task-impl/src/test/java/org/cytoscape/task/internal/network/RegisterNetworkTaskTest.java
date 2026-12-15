package org.cytoscape.task.internal.network;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.cytoscape.application.CyApplicationManager;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNetworkManager;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.model.CyNetworkViewManager;
import org.cytoscape.view.vizmap.VisualMappingManager;
import org.cytoscape.work.TaskMonitor;
import org.junit.Test;

public class RegisterNetworkTaskTest {

	@Test
	public void testSetsCurrentNetworkAndView() throws Exception {
		// CYTOSCAPE-12966: only the current view was set, so there was no current network until the UI was updated
		var net = mock(CyNetwork.class);
		var view = mock(CyNetworkView.class);
		when(view.getModel()).thenReturn(net);
		
		var appManager = mock(CyApplicationManager.class);
		var registrar = mock(CyServiceRegistrar.class);
		when(registrar.getService(CyApplicationManager.class)).thenReturn(appManager);
		when(registrar.getService(CyNetworkManager.class)).thenReturn(mock(CyNetworkManager.class));
		when(registrar.getService(CyNetworkViewManager.class)).thenReturn(mock(CyNetworkViewManager.class));
		when(registrar.getService(VisualMappingManager.class)).thenReturn(mock(VisualMappingManager.class));
		
		new RegisterNetworkTask(view, null, registrar).run(mock(TaskMonitor.class));
		
		verify(appManager).setCurrentNetworkView(view);
		verify(appManager).setCurrentNetwork(net);
		verify(appManager).setSelectedNetworkViews(List.of(view));
	}
}
