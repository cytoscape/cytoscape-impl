package org.cytoscape.search.internal.search;

/*
 * #%L
 * Cytoscape Search Impl (search-impl)
 * $Id:$
 * $HeadURL:$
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


import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.LongPredicate;

import org.cytoscape.event.CyEventHelper;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyTable;
import org.cytoscape.model.events.RowSetRecord;
import org.cytoscape.model.events.RowsSetEvent;
import org.cytoscape.work.AbstractTask;
import org.cytoscape.work.TaskMonitor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Makes the nodes and edges found by a search the only selected ones in the network.
 *
 * @author churas
 */
public class NodeAndEdgeSelectorTask extends AbstractTask {

	private static final Logger logger = LoggerFactory.getLogger(NodeAndEdgeSelectorTask.class);

	/** How many rows to change between progress updates. */
	public static final int PROGRESS_UPDATE_FREQ = 10000;
	
	private final CyEventHelper eventHelper;
	private final CyNetwork network;
	private final SearchResults searchResults;
	
	
	public NodeAndEdgeSelectorTask(CyEventHelper eventHelper, CyNetwork network, SearchResults searchResults) {
		this.eventHelper = eventHelper;
		this.network = network;
		this.searchResults = searchResults;
	}

	@Override
	public void run(TaskMonitor tm) {
		selectNodesAndEdges(tm);
	}
	
	/**
	 * Selects the nodes and edges found in the search results and unselects all the others.
	 * If the network is null or has no nodes this method just returns. If the task is cancelled
	 * the selection can be left partly updated.
	 */
	public void selectNodesAndEdges(TaskMonitor tm) {
		if (network == null || network.getNodeCount() == 0)
			return;

		CyTable nodeTable = network.getDefaultNodeTable();
		CyTable edgeTable = network.getDefaultEdgeTable();
		Set<Long> nodeHits = getHits(nodeTable);
		Set<Long> edgeHits = getHits(edgeTable);
		boolean noHits = nodeHits.isEmpty() && edgeHits.isEmpty();
		
		if (noHits)
			tm.setStatusMessage("Could not find any match.");
		else
			tm.setStatusMessage("Selecting " + count(nodeHits, "node") + " and " + count(edgeHits, "edge"));

		long startTime = System.currentTimeMillis();
		tm.setProgress(0.0);
		updateSelection(nodeTable, nodeHits, suid -> network.getNode(suid) != null, tm);
		updateSelection(edgeTable, edgeHits, suid -> network.getEdge(suid) != null, tm);
		
		if (cancelled)
			return;
		
		if (noHits)
			tm.setTitle("Search Finished");
		else
			tm.setStatusMessage("Selecting " + count(nodeHits, "node") + " and " + count(edgeHits, "edge")
					+ " completed in " + (System.currentTimeMillis() - startTime) + " ms");
		tm.setProgress(1.0);
	}
	
	private static String count(Set<Long> hits, String name) {
		return hits.size() + " " + name + (hits.size() == 1 ? "" : "s");
	}
	
	private Set<Long> getHits(CyTable table) {
		List<String> ids = searchResults.getResultsFor(table);
		if (ids == null)
			return Set.of();
		
		var hits = new HashSet<Long>(ids.size() * 2);
		for (String id : ids)
			hits.add(Long.valueOf(id));
		return hits;
	}

	/**
	 * Changes only the rows whose selection state is wrong, then fires one event for all of them.
	 * With one event per batch of rows, every listener that looks at the whole selection would do so 
	 * many times over, which is very slow in large networks (CYTOSCAPE-13122).
	 */
	private void updateSelection(CyTable table, Set<Long> hits, LongPredicate exists, TaskMonitor tm) {
		var selected = new HashSet<Long>(table.getMatchingKeys(CyNetwork.SELECTED, true, Long.class));
		var changes = new ArrayList<RowSetRecord>();
		
		eventHelper.silenceEventSource(table);
		try {
			int total = selected.size() + hits.size();
			int counter = 0;
			
			for (Long suid : selected) {
				if (cancelled)
					break;
				if (!hits.contains(suid) && exists.test(suid))
					changes.add(setSelected(table, suid, Boolean.FALSE));
				if (++counter % PROGRESS_UPDATE_FREQ == 0)
					tm.setProgress((double) counter / total);
			}
			for (Long suid : hits) {
				if (cancelled)
					break;
				if (!selected.contains(suid)) {
					if (exists.test(suid))
						changes.add(setSelected(table, suid, Boolean.TRUE));
					else
						logger.warn("Unknown node or edge identifier " + suid);
				}
				if (++counter % PROGRESS_UPDATE_FREQ == 0)
					tm.setProgress((double) counter / total);
			}
		} finally {
			eventHelper.unsilenceEventSource(table);
		}
		
		// Also when cancelled, the rest of Cytoscape must know about the rows that were already changed.
		if (!changes.isEmpty())
			eventHelper.fireEvent(new RowsSetEvent(table, changes));
	}
	
	private static RowSetRecord setSelected(CyTable table, Long suid, Boolean value) {
		var row = table.getRow(suid);
		row.set(CyNetwork.SELECTED, value);
		return new RowSetRecord(row, CyNetwork.SELECTED, value, value);
	}
}
