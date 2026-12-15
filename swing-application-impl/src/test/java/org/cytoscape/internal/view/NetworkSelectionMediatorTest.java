package org.cytoscape.internal.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Font;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.swing.SwingUtilities;

import org.cytoscape.application.CyApplicationManager;
import org.cytoscape.application.events.SetCurrentNetworkEvent;
import org.cytoscape.application.events.SetCurrentNetworkViewEvent;
import org.cytoscape.application.events.SetSelectedNetworkViewsEvent;
import org.cytoscape.application.events.SetSelectedNetworksEvent;
import org.cytoscape.application.internal.CyApplicationManagerImpl;
import org.cytoscape.event.CyEventHelper;
import org.cytoscape.internal.SessionHandler;
import org.cytoscape.internal.io.SessionIO;
import org.cytoscape.internal.model.RootNetworkManager;
import org.cytoscape.internal.view.GridViewToggleModel.Mode;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNetworkManager;
import org.cytoscape.model.NetworkTestSupport;
import org.cytoscape.property.CyProperty;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.session.CySession;
import org.cytoscape.session.CySessionManager;
import org.cytoscape.session.events.SessionAboutToBeLoadedEvent;
import org.cytoscape.session.events.SessionLoadedEvent;
import org.cytoscape.util.swing.IconManager;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.model.CyNetworkViewManager;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

/**
 * Uses the actual application manager and UI panels, because the bugs tested here are caused by their interaction.
 * The tests run on the JUnit thread--which plays the role of the task thread--and not on the EDT. 
 */
public class NetworkSelectionMediatorTest {

	@Mock private CyServiceRegistrar registrar;
	@Mock private CyEventHelper eventHelper;
	@Mock private CyNetworkManager netMgr;
	@Mock private CyNetworkViewManager viewMgr;
	@Mock private IconManager iconMgr;
	@Mock private CyProperty<Properties> cyProps;
	@Mock private CytoscapeDesktop desktop;
	
	private final NetworkTestSupport netSupport = new NetworkTestSupport();
	private final Set<CyNetwork> networks = new LinkedHashSet<>();
	private final Map<CyNetwork, CyNetworkView> views = new LinkedHashMap<>();
	
	private CyApplicationManager appMgr;
	private NetworkMainPanel netPanel;
	private NetworkViewMainPanel viewPanel;
	private NetworkSelectionMediator mediator;
	private SessionHandler sessionHandler;
	
	@Before
	public void setUp() throws Exception {
		MockitoAnnotations.initMocks(this);
		
		when(registrar.getService(CyEventHelper.class)).thenReturn(eventHelper);
		when(registrar.getService(CyNetworkManager.class)).thenReturn(netMgr);
		when(registrar.getService(CyNetworkViewManager.class)).thenReturn(viewMgr);
		when(registrar.getService(IconManager.class)).thenReturn(iconMgr);
		when(registrar.getService(CyProperty.class, "(cyPropertyName=cytoscape3.props)")).thenReturn(cyProps);
		when(cyProps.getProperties()).thenReturn(new Properties());
		
		var font = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
		when(iconMgr.getIconFont(anyFloat())).thenReturn(font);
		when(iconMgr.getIconFont(anyString(), anyFloat())).thenReturn(font);
		
		when(netMgr.getNetworkSet()).thenAnswer(i -> new LinkedHashSet<>(networks));
		when(netMgr.networkExists(anyLong())).thenAnswer(
				i -> networks.stream().anyMatch(n -> n.getSUID().equals(i.getArgument(0))));
		when(viewMgr.getNetworkViews(any())).thenAnswer(i -> getViews((CyNetwork) i.getArgument(0)));
		when(viewMgr.viewExists(any())).thenAnswer(i -> !getViews((CyNetwork) i.getArgument(0)).isEmpty());
		
		appMgr = new CyApplicationManagerImpl(registrar);
		when(registrar.getService(CyApplicationManager.class)).thenReturn(appMgr);
		
		doAnswer(i -> {
			fireEvent(i.getArgument(0));
			return null;
		}).when(eventHelper).fireEvent(any());
		
		SwingUtilities.invokeAndWait(() -> {
			var menus = new CytoscapeMenus(new CytoscapeMenuBar(registrar), new CytoscapeToolBar(registrar));
			netPanel = new NetworkMainPanel(new NetworkSearchBar(registrar), registrar);
			viewPanel = new NetworkViewMainPanel(
					new GridViewToggleModel(Mode.VIEW), menus, Comparator.comparing(CyNetworkView::getSUID), registrar);
			
			mediator = new NetworkSelectionMediator(netPanel, viewPanel, new RootNetworkManager(registrar), registrar);
			sessionHandler = new SessionHandler(desktop, mediator, mock(SessionIO.class), netPanel, registrar);
		});
	}
	
	@Test
	public void testLoadSessionRestoresMultipleSelection() throws Exception {
		var nets = createNetworks(5, true);
		var selected = nets.subList(1, 4);
		
		loadSession(nets, selected);
		
		assertSelection(selected);
	}
	
	/** The original selection must also be restored when there is a previous session with another selection. */
	@Test
	public void testLoadSessionAfterAnotherOne() throws Exception {
		var nets1 = createNetworks(3, true);
		loadSession(nets1, nets1.subList(0, 1));
		assertSelection(nets1.subList(0, 1));
		
		var nets2 = createNetworks(5, true);
		var selected = nets2.subList(1, 5);
		loadSession(nets2, selected);
		
		assertSelection(selected);
	}
	
	@Test
	public void testLoadSessionWithSelectedNetworksWithoutViews() throws Exception {
		var nets = createNetworks(4, false);
		addView(nets.get(2));
		
		loadSession(nets, nets.subList(0, 3)); // The current network (the first selected one) has no views
		
		assertSelection(nets.subList(0, 3));
	}
	
	@Test
	public void testLoadSessionWithNoSelection() throws Exception {
		var nets1 = createNetworks(3, true);
		loadSession(nets1, nets1);
		
		loadSession(createNetworks(3, true), Collections.emptyList());
		
		assertSelection(Collections.emptyList());
	}
	
	@Test
	public void testLoadEmptySession() throws Exception {
		var nets = createNetworks(3, true);
		loadSession(nets, nets);
		
		loadSession(Collections.emptyList(), Collections.emptyList());
		
		assertSelection(Collections.emptyList());
	}
	
	/** Apps or scripts can change the state after the session is loaded, but before the UI has been updated. */
	@Test
	public void testSetCurrentNetworkBeforeUIIsRestored() throws Exception {
		var nets = createNetworks(5, true);
		loadSession(nets, nets.subList(0, 3), () -> appMgr.setCurrentNetwork(nets.get(4)));
		
		assertSelection(nets.subList(4, 5));
	}
	
	@Test
	public void testSetCurrentViewBeforeUIIsRestored() throws Exception {
		var nets = createNetworks(5, true);
		loadSession(nets, nets.subList(0, 3), () -> appMgr.setCurrentNetworkView(views.get(nets.get(4))));
		
		assertSelection(nets.subList(4, 5));
	}
	
	@Test
	public void testSetSelectedNetworksBeforeUIIsRestored() throws Exception {
		var nets = createNetworks(5, true);
		loadSession(nets, nets.subList(0, 3), () -> appMgr.setSelectedNetworks(nets.subList(0, 5)));
		
		assertSelection(nets);
	}
	
	/** The regular synchronization must be working again after a session is loaded. */
	@Test
	public void testSelectionIsSyncedAfterSessionIsLoaded() throws Exception {
		var nets = createNetworks(5, true);
		loadSession(nets, nets.subList(0, 2));
		
		// From the model to the UI
		appMgr.setCurrentNetwork(nets.get(3));
		flushEDT();
		assertSelection(nets.subList(3, 4));
		
		appMgr.setSelectedNetworks(nets.subList(2, 5));
		flushEDT();
		assertSelected(nets.subList(2, 5));
		assertEquals(nets.get(3), netPanel.getCurrentNetwork());
		
		// From the UI to the model
		SwingUtilities.invokeAndWait(() -> netPanel.selectAndSetCurrent(netPanel.getSubNetworkPanel(nets.get(1))));
		flushEDT();
		assertSelection(nets.subList(1, 2));
	}
	
	// ==[ PRIVATE METHODS ]============================================================================================
	
	private void loadSession(List<CyNetwork> newNetworks, List<CyNetwork> selected) throws Exception {
		loadSession(newNetworks, selected, () -> { });
	}
	
	/**
	 * Goes through the same steps as the Open Session task and CySessionManagerImpl.
	 * It flushes the EDT between them, because that's the worst case scenario for the original race conditions.
	 * 
	 * @param beforeUIRestored executed after the session is loaded, but before the UI is updated on the EDT
	 */
	private void loadSession(List<CyNetwork> newNetworks, List<CyNetwork> selected, Runnable beforeUIRestored)
			throws Exception {
		fireEvent(new SessionAboutToBeLoadedEvent(this));
		
		// Dispose the current session
		appMgr.setCurrentNetworkView(null);
		appMgr.setSelectedNetworkViews(Collections.emptyList());
		appMgr.setCurrentNetwork(null);
		networks.clear();
		flushEDT();
		
		// Restore the new one
		for (var n : newNetworks)
			n.getRow(n).set(CyNetwork.SELECTED, selected.contains(n));
		
		networks.addAll(newNetworks);
		flushEDT();
		
		var selectedViews = new ArrayList<>(getViews(selected));
		
		if (!selectedViews.isEmpty())
			appMgr.setCurrentNetworkView(selectedViews.get(0));
		
		appMgr.setSelectedNetworkViews(selectedViews);
		flushEDT();
		
		if (!selected.isEmpty()) {
			var net = selected.get(0);
			appMgr.setCurrentNetwork(net);
			flushEDT();
			appMgr.setCurrentNetworkView(getViews(net).stream().findFirst().orElse(null));
			flushEDT();
			appMgr.setSelectedNetworks(selected);
			flushEDT();
		}
		
		var session = new CySession.Builder().networks(new LinkedHashSet<>(newNetworks)).build();
		var latch = new CountDownLatch(1);
		SwingUtilities.invokeLater(() -> {
			try {
				latch.await(10, TimeUnit.SECONDS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		});
		
		try {
			fireEvent(new SessionLoadedEvent(mock(CySessionManager.class), session, "test.cys"));
			beforeUIRestored.run();
		} finally {
			latch.countDown();
		}
		
		flushEDT();
	}
	
	private void fireEvent(Object e) {
		if (mediator == null)
			return;
		
		if (e instanceof SetCurrentNetworkEvent evt)
			mediator.handleEvent(evt);
		else if (e instanceof SetCurrentNetworkViewEvent evt)
			mediator.handleEvent(evt);
		else if (e instanceof SetSelectedNetworksEvent evt)
			mediator.handleEvent(evt);
		else if (e instanceof SetSelectedNetworkViewsEvent evt)
			mediator.handleEvent(evt);
		else if (e instanceof SessionAboutToBeLoadedEvent evt)
			mediator.handleEvent(evt);
		else if (e instanceof SessionLoadedEvent evt)
			sessionHandler.handleEvent(evt);
	}
	
	/** Asserts the whole state, when the first selected network is also expected to be the current one. */
	private void assertSelection(List<CyNetwork> selected) {
		assertSelected(selected);
		
		var net = selected.isEmpty() ? null : selected.get(0);
		assertEquals("Current network (model)", net, appMgr.getCurrentNetwork());
		assertEquals("Current network (UI)", net, netPanel.getCurrentNetwork());
		
		var view = net == null ? null : views.get(net);
		
		if (view == null) {
			assertNull("Current view (model)", appMgr.getCurrentNetworkView());
			assertNull("Current view (UI)", viewPanel.getCurrentNetworkView());
		} else {
			assertEquals("Current view (model)", view, appMgr.getCurrentNetworkView());
			assertEquals("Current view (UI)", view, viewPanel.getCurrentNetworkView());
		}
	}
	
	private void assertSelected(List<CyNetwork> selected) {
		var nets = new HashSet<>(selected);
		assertEquals("Selected networks (model)", nets, new HashSet<>(appMgr.getSelectedNetworks()));
		assertEquals("Selected networks (UI)", nets, netPanel.getSelectedNetworks(false));
		
		var selectedViews = new HashSet<>(getViews(selected));
		assertEquals("Selected views (model)", selectedViews, new HashSet<>(appMgr.getSelectedNetworkViews()));
		assertEquals("Selected views (UI)", selectedViews, new HashSet<>(viewPanel.getSelectedNetworkViews()));
	}
	
	private List<CyNetwork> createNetworks(int count, boolean createViews) {
		var list = new ArrayList<CyNetwork>();
		
		for (int i = 0; i < count; i++) {
			var net = netSupport.getNetwork();
			net.getRow(net).set(CyNetwork.NAME, "Network " + i);
			list.add(net);
			
			if (createViews)
				addView(net);
		}
		
		return list;
	}
	
	private void addView(CyNetwork net) {
		var view = mock(CyNetworkView.class);
		when(view.getModel()).thenReturn(net);
		when(view.getSUID()).thenReturn(net.getSUID() + 1_000_000L);
		views.put(net, view);
	}
	
	private Collection<CyNetworkView> getViews(CyNetwork net) {
		return getViews(Arrays.asList(net));
	}
	
	private Collection<CyNetworkView> getViews(Collection<CyNetwork> nets) {
		return nets.stream().filter(views::containsKey).map(views::get).toList();
	}
	
	private static void flushEDT() throws Exception {
		SwingUtilities.invokeAndWait(() -> { });
	}
}
