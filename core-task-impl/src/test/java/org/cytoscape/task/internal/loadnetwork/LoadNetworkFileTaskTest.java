package org.cytoscape.task.internal.loadnetwork;

import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.File;
import java.util.Collections;

import org.cytoscape.task.internal.export.network.LoadNetworkFileTask;
import org.cytoscape.task.internal.export.network.LoadNetworkFileTaskFactoryImpl;
import org.cytoscape.work.Task;
import org.cytoscape.work.TaskFactory;
import org.cytoscape.work.TaskIterator;
import org.cytoscape.work.TaskMonitor;
import org.cytoscape.work.TunableSetter;
import org.junit.Before;
import org.junit.Test;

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

public class LoadNetworkFileTaskTest extends AbstractLoadNetworkTaskTester {

	File file;
	TunableSetter ts = mock(TunableSetter.class);

	@Before
	public void setUp() throws Exception {
		file = new File("/tmp/asdfasdf");
		uri = file.toURI();
		super.setUp();
	}

	@Test
	public void testRun() throws Exception {
		when(netViewManager.getNetworkViews(net)).thenReturn(Collections.singletonList(view));
		TaskFactory factory = new LoadNetworkFileTaskFactoryImpl(serviceRegistrar);
		TaskIterator ti = factory.createTaskIterator();
		TaskMonitor tm = mock(TaskMonitor.class);
		boolean first = true;
		
		while (ti.hasNext()) {
			Task t = ti.next();
			if (first) {
				((LoadNetworkFileTask) t).file = file;
				first = false;
			}
			t.run(tm);
		}
		verify(netManager).addNetwork(net, false);
		// verify(viewManager).addNetworkView(view);
		// CYTOSCAPE-12966: the current network must be set too, not only the current view
		verify(applicationManager).setCurrentNetworkView(view);
		verify(applicationManager).setCurrentNetwork(net);
		verify(tm,atLeast(1)).setProgress(1.0);
	}

	@Test(expected = NullPointerException.class)
	public void testNullFile() throws Exception {
		TaskFactory factory = new LoadNetworkFileTaskFactoryImpl(serviceRegistrar);
		TaskIterator ti = factory.createTaskIterator();
		TaskMonitor tm = mock(TaskMonitor.class);
		boolean first = true;
		
		while (ti.hasNext()) {
			Task t = ti.next();
			if (first) {
				((LoadNetworkFileTask) t).file = null;
				first = false;
			}
			t.run(tm);
		}
	}
}
