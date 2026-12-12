package org.cytoscape.edge.bundler.internal;


/*
 * #%L
 * Cytoscape Edge Bundler Impl (edge-bundler-impl)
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

import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.task.AbstractNetworkViewTaskFactory;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.work.TaskIterator;

public class KdeEdgeBundlerTaskFactory extends AbstractNetworkViewTaskFactory {

	private final int selection;
	private final CyServiceRegistrar serviceRegistrar;

	public KdeEdgeBundlerTaskFactory(int selection, CyServiceRegistrar serviceRegistrar) {
		this.selection = selection;
		this.serviceRegistrar = serviceRegistrar;
	}

	@Override
	public TaskIterator createTaskIterator(CyNetworkView view) {
		return new TaskIterator(new KdeEdgeBundlerTask(view, selection, serviceRegistrar));
	}
}
