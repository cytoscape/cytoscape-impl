package org.cytoscape.task.internal.filter;

import java.util.ArrayList;
import java.util.Collection;

import org.cytoscape.filter.model.TransformerSink;
import org.cytoscape.model.CyEdge;
import org.cytoscape.model.CyIdentifiable;
import org.cytoscape.model.CyNode;

/**
 * Collects the filter's results. The filter engine calls collect() from several threads at once
 * when a network has more than 100,000 nodes and edges, so it must be thread-safe (CYTOSCAPE-12811).
 */
class Sink implements TransformerSink<CyIdentifiable> {

	private Collection<CyNode> nodes = new ArrayList<>();
	private Collection<CyEdge> edges = new ArrayList<>();
	
	@Override
	public synchronized void collect(CyIdentifiable element) {
		if(element instanceof CyNode)
			nodes.add((CyNode)element);
		else if(element instanceof CyEdge)
			edges.add((CyEdge)element);
	}
	
	public synchronized Collection<CyNode> getNodes() {
		return nodes;
	}
	
	public synchronized Collection<CyEdge> getEdges() {
		return edges;
	}

	public synchronized int getNodeCount() {
		return nodes.size();
	}
	
	public synchronized int getEdgeCount() {
		return edges.size();
	}
}
