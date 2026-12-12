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

import static org.cytoscape.view.presentation.property.BasicVisualLexicon.EDGE_BEND;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.cytoscape.edge.bundler.internal.kde.PolylineOps;
import org.cytoscape.model.CyEdge;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyTable;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.model.View;
import org.cytoscape.view.presentation.property.values.Bend;
import org.cytoscape.view.presentation.property.values.BendFactory;
import org.cytoscape.view.presentation.property.values.Handle;
import org.cytoscape.view.presentation.property.values.HandleFactory;
import org.cytoscape.view.vizmap.VisualMappingFunction;
import org.cytoscape.view.vizmap.VisualMappingFunctionFactory;
import org.cytoscape.view.vizmap.VisualMappingManager;
import org.cytoscape.view.vizmap.VisualStyle;
import org.cytoscape.view.vizmap.mappings.DiscreteMapping;

/**
 * Stores bundled edge shapes as edge bends, through a discrete mapping from
 * the {@value #BEND_MAP_COLUMN} edge column (holding the edge SUID) to a Bend.
 * Uses the same column as the force-directed bundler, so the two interoperate.
 */
final class BendWriter {

	static final String BEND_MAP_COLUMN = "BEND_MAP_ID";

	private BendWriter() {
	}

	@SuppressWarnings("unchecked")
	static void write(CyNetworkView view, List<View<CyEdge>> edges, float[] pts, int S, int numHandles,
			CyServiceRegistrar registrar) {
		final HandleFactory hf = registrar.getService(HandleFactory.class);
		final BendFactory bf = registrar.getService(BendFactory.class);
		final VisualMappingManager vmm = registrar.getService(VisualMappingManager.class);
		final VisualMappingFunctionFactory discreteFactory = registrar
				.getService(VisualMappingFunctionFactory.class, "(mapping.type=discrete)");

		final CyNetwork network = view.getModel();
		final CyTable edgeTable = network.getTable(CyEdge.class, CyNetwork.LOCAL_ATTRS);
		if (edgeTable.getColumn(BEND_MAP_COLUMN) == null)
			edgeTable.createColumn(BEND_MAP_COLUMN, Long.class, false);

		final Map<Long, Bend> values = new HashMap<>();
		for (int e = 0; e < edges.size(); e++) {
			final View<CyEdge> ev = edges.get(e);
			final Long suid = ev.getModel().getSUID();
			network.getRow(ev.getModel()).set(BEND_MAP_COLUMN, suid);
			final float[] h = PolylineOps.toHandles(pts, e, S, numHandles);
			final Bend bend = bf.createBend();
			final List<Handle> handles = bend.getAllHandles();
			for (int j = 0; j < numHandles; j++)
				handles.add(hf.createHandle(view, ev, h[2 * j], h[2 * j + 1]));
			values.put(suid, bend);
		}

		final VisualStyle style = vmm.getVisualStyle(view);
		final VisualMappingFunction<?, Bend> existing = style.getVisualMappingFunction(EDGE_BEND);
		final DiscreteMapping<Long, Bend> mapping;
		if (existing instanceof DiscreteMapping && BEND_MAP_COLUMN.equals(existing.getMappingColumnName())
				&& Long.class.equals(existing.getMappingColumnType())) {
			mapping = (DiscreteMapping<Long, Bend>) existing;
		} else {
			mapping = (DiscreteMapping<Long, Bend>) discreteFactory.createVisualMappingFunction(BEND_MAP_COLUMN,
					Long.class, EDGE_BEND);
			style.addVisualMappingFunction(mapping);
		}
		mapping.putAll(values);
	}
}
