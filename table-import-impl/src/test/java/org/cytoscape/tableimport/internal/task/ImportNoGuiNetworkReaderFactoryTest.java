package org.cytoscape.tableimport.internal.task;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Properties;

import org.cytoscape.application.CyApplicationManager;
import org.cytoscape.io.read.CyNetworkReader;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNetworkManager;
import org.cytoscape.model.CyRow;
import org.cytoscape.property.CyProperty;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.session.CyNetworkNaming;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.model.CyNetworkViewFactory;
import org.cytoscape.view.model.CyNetworkViewManager;
import org.cytoscape.view.vizmap.VisualMappingManager;
import org.cytoscape.view.vizmap.VisualStyle;
import org.cytoscape.work.TaskMonitor;
import org.junit.Test;

public class ImportNoGuiNetworkReaderFactoryTest {

	@Test
	@SuppressWarnings("unchecked")
	public void testImportSetsCurrentNetworkAndView() throws Exception {
		// CYTOSCAPE-12966: only the current view was set, so there was no current network until the UI was updated
		var row = mock(CyRow.class);
		when(row.get(CyNetwork.NAME, String.class)).thenReturn("Net 1");
		var net = mock(CyNetwork.class);
		when(net.getRow(net)).thenReturn(row);
		var view = mock(CyNetworkView.class);
		when(view.getModel()).thenReturn(net);
		
		var reader = mock(CyNetworkReader.class);
		when(reader.getNetworks()).thenReturn(new CyNetwork[] { net });
		when(reader.buildCyNetworkView(net)).thenReturn(view);
		
		var vmManager = mock(VisualMappingManager.class);
		when(vmManager.getCurrentVisualStyle()).thenReturn(mock(VisualStyle.class));
		var props = mock(CyProperty.class);
		when(props.getProperties()).thenReturn(new Properties());
		
		var appManager = mock(CyApplicationManager.class);
		var registrar = mock(CyServiceRegistrar.class);
		when(registrar.getService(CyApplicationManager.class)).thenReturn(appManager);
		when(registrar.getService(CyNetworkManager.class)).thenReturn(mock(CyNetworkManager.class));
		when(registrar.getService(CyNetworkViewManager.class)).thenReturn(mock(CyNetworkViewManager.class));
		when(registrar.getService(CyNetworkNaming.class)).thenReturn(mock(CyNetworkNaming.class));
		when(registrar.getService(VisualMappingManager.class)).thenReturn(vmManager);
		when(registrar.getService(CyNetworkViewFactory.class, "(id=NullCyNetworkViewFactory)"))
				.thenReturn(mock(CyNetworkViewFactory.class));
		when(registrar.getService(CyProperty.class, "(cyPropertyName=cytoscape3.props)")).thenReturn(props);
		
		var factory = new ImportNoGuiNetworkReaderFactory(false, null, registrar);
		factory.new GenerateNetworkViewsTask(reader).run(mock(TaskMonitor.class));
		
		verify(appManager).setCurrentNetworkView(view);
		verify(appManager).setCurrentNetwork(net);
	}
}
