package org.cytoscape.task.internal.filter;

import static org.junit.Assert.assertEquals;

import java.util.Collections;
import java.util.HashSet;

import org.cytoscape.filter.internal.CyNetworkSource;
import org.cytoscape.filter.internal.work.TransformerManagerImpl;
import org.cytoscape.filter.model.AbstractTransformer;
import org.cytoscape.filter.model.Filter;
import org.cytoscape.model.CyIdentifiable;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.model.NetworkTestSupport;
import org.junit.Test;

/**
 * CYTOSCAPE-12811: a filter run from a command lost results on large networks, because the filter
 * engine calls the sink from several threads when there are more than 100,000 nodes and edges.
 */
public class SinkTest {

	private static class OddNodeFilter extends AbstractTransformer<CyNetwork, CyIdentifiable>
			implements Filter<CyNetwork, CyIdentifiable> {
		@Override
		public String getName() { return "odd nodes"; }
		@Override
		public String getId() { return "OddNodeFilter"; }
		@Override
		public Class<CyNetwork> getContextType() { return CyNetwork.class; }
		@Override
		public Class<CyIdentifiable> getElementType() { return CyIdentifiable.class; }
		@Override
		public boolean accepts(CyNetwork network, CyIdentifiable element) {
			// Read the row and match a regular expression, like the ticket's column filter,
			// so the worker threads overlap
			return element instanceof CyNode
					&& network.getRow(element).get(CyNetwork.NAME, String.class).matches("[A-Z0-9]*[13579]");
		}
	}

	@Test
	public void testLargeNetworkKeepsAllResults() {
		CyNetwork network = new NetworkTestSupport().getNetwork();
		int expected = 0;
		for (int i = 0; i < 150_000; i++) {
			CyNode node = network.addNode();
			network.getRow(node).set(CyNetwork.NAME, "GENE" + i);
			if (i % 2 == 1)
				expected++;
		}

		TransformerManagerImpl transformerManager = new TransformerManagerImpl();
		transformerManager.registerTransformerSource(new CyNetworkSource(), Collections.emptyMap());

		for (int run = 0; run < 5; run++) {
			Sink sink = new Sink();
			transformerManager.execute(network, Collections.singletonList(new OddNodeFilter()), sink);
			assertEquals(expected, sink.getNodeCount());
			assertEquals(expected, new HashSet<>(sink.getNodes()).size());
		}
	}
}
