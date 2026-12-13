package org.cytoscape.layout.elk.internal;

/*
 * #%L
 * Cytoscape ELK Layout Impl (layout-elk-impl)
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

import java.util.Set;

import org.cytoscape.model.CyNode;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.view.layout.AbstractLayoutAlgorithm;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.model.View;
import org.cytoscape.work.TaskIterator;
import org.cytoscape.work.undo.UndoSupport;

/**
 * Hierarchical layout backed by ELK Layered (Eclipse Layout Kernel).
 */
public class ElkLayeredLayout extends AbstractLayoutAlgorithm {

	public static final String COMPUTER_NAME = "hierarchical-elk";
	public static final String HUMAN_NAME = "Hierarchical Layout (ELK)";

	private final CyServiceRegistrar serviceRegistrar;

	public ElkLayeredLayout(CyServiceRegistrar serviceRegistrar, UndoSupport undoSupport) {
		super(COMPUTER_NAME, HUMAN_NAME, undoSupport);
		this.serviceRegistrar = serviceRegistrar;
	}

	@Override
	public TaskIterator createTaskIterator(CyNetworkView networkView, Object context, Set<View<CyNode>> nodesToLayOut,
			String attrName) {
		return new TaskIterator(new ElkLayeredLayoutTask(toString(), networkView, nodesToLayOut,
				(ElkLayeredLayoutContext) context, attrName, undoSupport, serviceRegistrar));
	}

	@Override
	public Object createLayoutContext() {
		return new ElkLayeredLayoutContext();
	}

	@Override
	public boolean getSupportsSelectedOnly() {
		return true;
	}
}
