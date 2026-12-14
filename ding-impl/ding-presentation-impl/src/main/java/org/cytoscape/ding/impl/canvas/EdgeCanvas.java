package org.cytoscape.ding.impl.canvas;

import org.cytoscape.ding.impl.DRenderingEngine;
import org.cytoscape.ding.impl.work.ProgressMonitor;
import org.cytoscape.graph.render.immed.GraphGraphics;
import org.cytoscape.graph.render.stateful.GraphRenderer;
import org.cytoscape.graph.render.stateful.LabelInfoProvider;
import org.cytoscape.graph.render.stateful.RenderDetailFlags;

public class EdgeCanvas<GP extends GraphicsProvider> extends DingCanvas<GP> {

	private final DRenderingEngine re;
	private final GraphGraphics graphGraphics;

	/**
	 * When painting into an image buffer the edges can be split across several buffers and cores,
	 * slices[0] is graphGraphics, the others draw into their own buffers. Created on first use.
	 */
	private GraphGraphics[] slices;
	private NetworkImageBuffer[] sliceBuffers;

	public EdgeCanvas(GP graphics, DRenderingEngine re) {
		super(graphics);
		this.re = re;
		this.graphGraphics = new GraphGraphics(graphics);
	}

	@Override
	public String getCanvasDebugName() {
		return "Edges";
	}

	@Override
	public void paint(ProgressMonitor pm, RenderDetailFlags flags) {
		var netViewSnapshot = re.getViewModelSnapshot();
		var edgeDetails = re.getEdgeDetails();
		var nodeDetails = re.getNodeDetails();
		var labelProvider = flags.has(RenderDetailFlags.OPT_LABEL_CACHE) ? re.getLabelCache() : LabelInfoProvider.NO_CACHE;

		graphGraphics.update(flags, true);

		if(PaintExecutors.EDGE_SLICE_COUNT > 1 && graphicsProvider instanceof NetworkImageBuffer buffer) {
			var slices = getSlices(buffer);
			int n = GraphRenderer.renderEdgesSliced(pm, slices, PaintExecutors.EDGE_SLICES, netViewSnapshot,
					flags, nodeDetails, edgeDetails, labelProvider);
			if(n > 1) {
				var compositor = new LayerCompositor();
				for(int i = 1; i < n; i++) {
					compositor.add(sliceBuffers[i].getImage());
				}
				compositor.composite(buffer.getImage(), null, PaintExecutors.EDGE_SLICES);
			}
		} else {
			GraphRenderer.renderEdges(pm, graphGraphics, netViewSnapshot, flags, nodeDetails, edgeDetails, labelProvider);
		}
	}

	private GraphGraphics[] getSlices(NetworkImageBuffer buffer) {
		if(slices == null) {
			int n = PaintExecutors.EDGE_SLICE_COUNT;
			slices = new GraphGraphics[n];
			sliceBuffers = new NetworkImageBuffer[n];
			slices[0] = graphGraphics;
			sliceBuffers[0] = buffer;
			for(int i = 1; i < n; i++) {
				sliceBuffers[i] = new NetworkImageBuffer(buffer.getTransform(), buffer.getImageType());
				slices[i] = new GraphGraphics(sliceBuffers[i]);
			}
		}
		return slices;
	}

}
