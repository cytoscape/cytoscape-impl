package org.cytoscape.task.internal.group;

import static org.mockito.Mockito.when;

import org.cytoscape.event.CyEventHelper;
import org.cytoscape.group.CyGroup;
import org.cytoscape.group.CyGroupFactory;
import org.cytoscape.group.CyGroupManager;
import org.cytoscape.group.internal.CyGroupFactoryImpl;
import org.cytoscape.group.internal.CyGroupManagerImpl;
import org.cytoscape.group.internal.LockedVisualPropertiesManager;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.model.NetworkTestSupport;
import org.cytoscape.model.internal.CyRootNetworkManagerImpl;
import org.cytoscape.model.subnetwork.CyRootNetwork;
import org.cytoscape.model.subnetwork.CyRootNetworkManager;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.view.model.CyNetworkViewManager;
import org.cytoscape.view.vizmap.VisualMappingManager;
import org.cytoscape.work.TaskMonitor;
import org.junit.Assert;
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
 * Copyright (C) 2010 - 2026 The Cytoscape Consortium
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

public class AbstractGroupTaskTest {
	
	AbstractGroupTask task;
	CyGroup group1;
	CyGroup group2;
	
	CyGroupManagerImpl groupManager;
	CyNetwork network;
	CyRootNetwork rootNetwork;
	
	NetworkTestSupport support;
	CyGroupFactory groupFactory;
	
	@Mock
	CyServiceRegistrar registrar;
	@Mock
	CyNetworkViewManager netViewMgr;
	@Mock
	VisualMappingManager vmMgr;
	
	@Mock
	private CyEventHelper eventHelper;
	
	@Before
	public void setUp() {
		MockitoAnnotations.initMocks(this);
		
		support = new NetworkTestSupport();
		network = support.getNetwork();
		
		CyRootNetworkManager rootNetworkManager = new CyRootNetworkManagerImpl();
		rootNetwork = rootNetworkManager.getRootNetwork(network);
		
		groupManager = new CyGroupManagerImpl(registrar);
		
		LockedVisualPropertiesManager lvpCache = new LockedVisualPropertiesManager(registrar);
		groupFactory = new CyGroupFactoryImpl(groupManager, lvpCache);
		
		when(registrar.getService(VisualMappingManager.class)).thenReturn(vmMgr);
		when(registrar.getService(CyNetworkViewManager.class)).thenReturn(netViewMgr);
		when(registrar.getService(CyEventHelper.class)).thenReturn(eventHelper);
		when(registrar.getService(CyGroupManager.class)).thenReturn(groupManager);
		
		group1 = groupFactory.createGroup(network, true);
		rootNetwork.getRow(group1.getGroupNode(), CyRootNetwork.SHARED_ATTRS).set(CyRootNetwork.SHARED_NAME, "group1");
		
		group2 = groupFactory.createGroup(network, true);
		rootNetwork.getRow(group2.getGroupNode(), CyRootNetwork.SHARED_ATTRS).set(CyRootNetwork.SHARED_NAME, "group2");
		
		task = new AbstractGroupTask(registrar) {
			@Override
			public void run(TaskMonitor tm) throws Exception {
			}
		};
		task.net = network;
	}
	
	@Test
	public void testGetGroup() {
		Assert.assertEquals(group1, task.getGroup("group1"));
		Assert.assertEquals(group2, task.getGroup("group2"));
	}

	@Test
	public void testNameGroupSetsTheNameInNetworksShowingTheGroupNode() {
		// CYTOSCAPE-13072: a group node shown while the group is expanded (compound nodes) had an empty name
		CyNode groupNode = network.addNode();
		CyGroup group = groupFactory.createGroup(network, groupNode, null, null, true);

		AbstractGroupTask.nameGroup(group, "Group 3");

		Assert.assertEquals("Group 3", rootNetwork.getRow(groupNode, CyRootNetwork.SHARED_ATTRS).get(CyRootNetwork.SHARED_NAME, String.class));
		Assert.assertEquals("Group 3", network.getRow(groupNode).get(CyNetwork.NAME, String.class));
		Assert.assertEquals(group, task.getGroup("Group 3"));

		// Renaming changes both
		AbstractGroupTask.nameGroup(group, "Renamed");
		Assert.assertEquals("Renamed", network.getRow(groupNode).get(CyNetwork.NAME, String.class));
		Assert.assertEquals(group, task.getGroup("Renamed"));
	}

	@Test
	public void testNameGroupWhenTheGroupNodeIsNotShown() {
		AbstractGroupTask.nameGroup(group1, "Group 4");
		Assert.assertEquals("Group 4", rootNetwork.getRow(group1.getGroupNode(), CyRootNetwork.SHARED_ATTRS).get(CyRootNetwork.SHARED_NAME, String.class));
	}
}
