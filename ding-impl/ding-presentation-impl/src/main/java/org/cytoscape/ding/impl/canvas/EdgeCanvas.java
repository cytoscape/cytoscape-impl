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
	 * When painting into an image buffer the edges can be split across several buffers and cores.
	 * Slice 0 is graphGraphics; each other slice draws into its own buffer, made the first time a frame uses
	 * that slice. A slice is stored only once its buffer exists, so a failed allocation is retried next frame.
	 */
	private final GraphGraphics[] slices = new GraphGraphics[Math.max(1, PaintExecutors.EDGE_SLICE_COUNT)];
	private final NetworkImageBuffer[] sliceBuffers = new NetworkImageBuffer[slices.length];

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
			int n = GraphRenderer.renderEdgesSliced(pm, slices.length, i -> getSlice(buffer, i), PaintExecutors.EDGE_SLICES,
					netViewSnapshot, flags, nodeDetails, edgeDetails, labelProvider);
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

	/** Called on the painting thread, before any slice is handed to another thread. */
	private GraphGraphics getSlice(NetworkImageBuffer buffer, int i) {
		if(i == 0)
			return graphGraphics;
		if(slices[i] == null) {
			var sliceBuffer = new NetworkImageBuffer(buffer.getTransform(), buffer.getImageType());
			var slice = new GraphGraphics(sliceBuffer);
			sliceBuffers[i] = sliceBuffer;
			slices[i] = slice;
		}
		return slices[i];
	}

}
