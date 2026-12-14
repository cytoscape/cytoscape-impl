package org.cytoscape.graph.render.stateful;

import static org.cytoscape.view.presentation.property.BasicVisualLexicon.EDGE_LABEL;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.EDGE_TARGET_ARROW_SHAPE;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_LABEL;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_X_LOCATION;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_Y_LOCATION;
import static org.junit.Assume.assumeTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.Locale;
import java.util.Random;

import org.cytoscape.ding.NetworkViewTestSupport;
import org.cytoscape.ding.impl.DEdgeDetails;
import org.cytoscape.ding.impl.DNodeDetails;
import org.cytoscape.ding.impl.DingRenderer;
import org.cytoscape.ding.impl.DRenderingEngine.UpdateType;
import org.cytoscape.ding.impl.canvas.CompositeImageCanvas;
import org.cytoscape.ding.impl.canvas.LayerCompositor;
import org.cytoscape.ding.impl.canvas.NetworkImageBuffer;
import org.cytoscape.ding.impl.canvas.NetworkTransform;
import org.cytoscape.ding.impl.canvas.PaintExecutors;
import org.cytoscape.ding.impl.work.NoOutputProgressMonitor;
import org.cytoscape.graph.render.immed.GraphGraphics;
import org.cytoscape.model.CyEdge;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.presentation.property.BasicVisualLexicon;
import org.cytoscape.view.model.CyNetworkViewSnapshot;
import org.cytoscape.view.presentation.property.ArrowShapeVisualProperty;
import org.cytoscape.ding.DVisualLexicon;
import org.junit.Test;
import org.mockito.Mockito;

/**
 * Headless benchmark of the Ding render pipeline.
 * <p>
 * Times each stage of a full-detail frame (spatial query, edge layer, node layer, compositing)
 * for a few synthetic networks, the same way CompositeImageCanvas paints a frame, but without
 * Swing or the DRenderingEngine timers.
 * <p>
 * Skipped as a unit test unless -Dding.benchmark=true. Surefire's heap (-Xmx256m) is too small for
 * the larger scenarios, so run it through main() instead. From the impl directory:
 * <pre>
 * mvn -o -q -pl ding-impl/ding-presentation-impl test-compile dependency:build-classpath -Dmdep.outputFile=target/test-classpath.txt
 * cd ding-impl/ding-presentation-impl
 * java -Xmx8g -Djava.awt.headless=true -cp target/test-classes:target/classes:$(cat target/test-classpath.txt) \
 *     org.cytoscape.graph.render.stateful.RenderBenchmark
 * </pre>
 * Optional: -Dding.benchmark.iterations=N (default 7), -Dding.benchmark.scenarios=name,name,
 * -Dding.benchmark.width=W -Dding.benchmark.height=H (default 1600x1000)
 * Results are printed and written to target/render-benchmark.txt.
 */
public class RenderBenchmark {

	private static final int WIDTH = Integer.getInteger("ding.benchmark.width", 1600);
	private static final int HEIGHT = Integer.getInteger("ding.benchmark.height", 1000);
	private static final int WARMUP = 3;
	private static final long SEED = 42;

	private static class Scenario {
		final String name;
		final int nodes;
		final int edgesPerNode;
		final boolean detail;
		final boolean labels;
		final boolean arrows;
		final double dpi;
		final double zoom; // 1.0 = fit whole network, >1 = zoomed in on the center

		Scenario(String name, int nodes, int edgesPerNode, boolean detail, boolean labels, boolean arrows, double dpi, double zoom) {
			this.name = name;
			this.nodes = nodes;
			this.edgesPerNode = edgesPerNode;
			this.detail = detail;
			this.labels = labels;
			this.arrows = arrows;
			this.dpi = dpi;
			this.zoom = zoom;
		}
	}

	private static final List<Scenario> SCENARIOS = List.of(
		new Scenario("labels-2k",        2_000, 2, true,  true,  true,  1.0, 1.0),
		new Scenario("labels-2k-hidpi",  2_000, 2, true,  true,  true,  2.0, 1.0),
		new Scenario("detail-20k",      20_000, 2, true,  false, true,  1.0, 1.0),
		new Scenario("detail-20k-zoom", 20_000, 2, true,  false, true,  1.0, 4.0),
		new Scenario("coarse-100k",    100_000, 2, false, false, false, 1.0, 1.0),
		// Mid-size network like the Yeast Gene Interactions sample (4k nodes, 28k edges): low detail is what the
		// fast canvas draws while panning, zooming and dragging nodes.
		new Scenario("yeast-fast",       4_000, 7, false, false, false, 1.0, 1.0),
		new Scenario("yeast-detail",     4_000, 7, true,  false, true,  1.0, 1.0)
	);

	/** LOD that forces the requested detail level regardless of element count. */
	private static class FixedLOD implements GraphLOD {
		final Scenario s;
		FixedLOD(Scenario s) { this.s = s; }
		@Override public RenderEdges renderEdges(int visibleNodeCount, int totalNodeCount, int totalEdgeCount) { return RenderEdges.TOUCHING_VISIBLE_NODES; }
		@Override public boolean detail(int n, int e)        { return s.detail; }
		@Override public boolean nodeBorders(int n, int e)   { return s.detail; }
		@Override public boolean nodeLabels(int n, int e)    { return s.labels; }
		@Override public boolean customGraphics(int n, int e){ return s.detail; }
		@Override public boolean edgeArrows(int n, int e)    { return s.arrows; }
		@Override public boolean dashedEdges(int n, int e)   { return s.detail; }
		@Override public boolean edgeAnchors(int n, int e)   { return s.detail; }
		@Override public boolean edgeLabels(int n, int e)    { return s.labels; }
		@Override public boolean textAsShape(int n, int e)   { return false; }
		@Override public boolean isEdgeBufferPanEnabled()    { return false; }
		@Override public boolean isLabelCacheEnabled()       { return true; }
		@Override public boolean isHidpiEnabled()            { return true; }
		@Override public double getNestedNetworkImageScaleFactor() { return 1.0; }
	}

	public static void main(String[] args) throws IOException {
		new RenderBenchmark().benchmark();
		System.exit(0); // DRenderingEngine-free, but Swing/AWT may leave non-daemon threads behind
	}

	@Test
	public void runBenchmark() throws IOException {
		assumeTrue("set -Dding.benchmark=true to run", Boolean.getBoolean("ding.benchmark"));
		benchmark();
	}

	private void benchmark() throws IOException {

		int iterations = Integer.getInteger("ding.benchmark.iterations", 7);
		String only = System.getProperty("ding.benchmark.scenarios");
		List<String> selected = only == null || only.isBlank() ? null : Arrays.asList(only.split(","));

		var out = new StringBuilder();
		out.append(String.format(Locale.ROOT, "Ding render benchmark  %dx%d  iterations=%d  cores=%d  java=%s  bufferImageType=%d  edgeSlices=%d%n",
				WIDTH, HEIGHT, iterations, Runtime.getRuntime().availableProcessors(), System.getProperty("java.version"),
				CompositeImageCanvas.BUFFER_IMAGE_TYPE, PaintExecutors.EDGE_SLICE_COUNT));
		out.append(String.format(Locale.ROOT, "%-18s %8s %8s %10s %10s %10s %10s %10s %10s %10s %10s %10s%n",
				"scenario", "nodes", "edges", "nodeQuery", "edgeQuery", "panQuery", "edges", "nodes", "composite", "frame", "parComp", "parFrame"));
		System.out.print(out);

		for (Scenario s : SCENARIOS) {
			if (selected != null && !selected.contains(s.name))
				continue;
			String line = run(s, iterations);
			System.out.print(line);
			out.append(line);
		}

		Path file = Path.of("target", "render-benchmark.txt");
		Files.createDirectories(file.getParent());
		try (var w = new PrintWriter(Files.newBufferedWriter(file))) {
			w.print(out);
		}
	}

	private String run(Scenario s, int iterations) {
		var support = new NetworkViewTestSupport();
		support.getNetworkTableManager();
		CyNetwork network = support.getNetwork();
		List<CyNode> nodes = buildNetwork(s, network);
		// Create the view after the model is complete: tests have no event plumbing to add views later.
		var lexicon = new DVisualLexicon();
		CyNetworkView view = support.getNetworkViewFactoryProvider()
				.createNetworkViewFactory(lexicon, DingRenderer.ID).createNetworkView(network);
		styleNetwork(s, network, view, nodes);

		var registrar = Mockito.mock(CyServiceRegistrar.class);
		var nodeDetails = new DNodeDetails(registrar);
		var edgeDetails = new DEdgeDetails(null);
		var labelCache = new LabelInfoCache(1000, false);
		var lod = new FixedLOD(s);

		var transform = new NetworkTransform(WIDTH, HEIGHT);
		transform.setDPIScaleFactor(s.dpi);
		fit(view.createSnapshot(), transform, s.zoom);

		int imageType = CompositeImageCanvas.BUFFER_IMAGE_TYPE;
		var edgeBuffer = new NetworkImageBuffer(transform, imageType);
		var nodeBuffer = new NetworkImageBuffer(transform, imageType);
		var composite = new NetworkImageBuffer(transform, CompositeImageCanvas.OPAQUE_COMPOSITE_TYPE);
		var edgeGrafx = new GraphGraphics(edgeBuffer);
		// Extra buffers for the edge slices of the parallel frame, as EdgeCanvas creates them.
		int sliceCount = PaintExecutors.EDGE_SLICE_COUNT;
		var sliceBuffers = new NetworkImageBuffer[sliceCount];
		var slices = new GraphGraphics[sliceCount];
		sliceBuffers[0] = edgeBuffer;
		slices[0] = edgeGrafx;
		for (int k = 1; k < sliceCount; k++) {
			sliceBuffers[k] = new NetworkImageBuffer(transform, imageType);
			slices[k] = new GraphGraphics(sliceBuffers[k]);
		}
		var nodeGrafx = new GraphGraphics(nodeBuffer);

		long[] tNodeQ = new long[iterations], tEdgeQ = new long[iterations], tEdges = new long[iterations],
				tNodes = new long[iterations], tComp = new long[iterations], tFrame = new long[iterations],
				tParFrame = new long[iterations], tParComp = new long[iterations], tPanQ = new long[iterations];
		int maxPixelDiff = 0;
		int[] slicesUsed = new int[1];

		// With ding.benchmark.moveNode, one node moves before each frame, as in a drag or an animation, so a
		// snapshot can't reuse anything that depends on node visual properties.
		boolean moveNode = Boolean.getBoolean("ding.benchmark.moveNode");
		var moved = view.getNodeView(nodes.get(0));
		double movedX = moved.getVisualProperty(BasicVisualLexicon.NODE_X_LOCATION);
		
		for (int i = -WARMUP; i < iterations; i++) {
			if (moveNode)
				moved.setVisualProperty(BasicVisualLexicon.NODE_X_LOCATION, movedX + (i & 1));
			// A fresh snapshot has an empty query cache, as after any model change.
			CyNetworkViewSnapshot snapshot = view.createSnapshot();
			long t0 = System.nanoTime();
			RenderDetailFlags flags = RenderDetailFlags.create(snapshot, transform, lod, UpdateType.ALL_FULL); // node query
			long t1 = System.nanoTime();
			var area = transform.getNetworkVisibleAreaNodeCoords();
			snapshot.getSpacialIndex2D().queryOverlapEdges(area.x, area.y, area.x + area.width, area.y + area.height, null);
			long t2 = System.nanoTime();

			edgeGrafx.update(flags, true);
			GraphRenderer.renderEdges(new NoOutputProgressMonitor(), edgeGrafx, snapshot, flags, nodeDetails, edgeDetails, labelCache);
			long t3 = System.nanoTime();

			nodeGrafx.update(flags, true);
			GraphRenderer.renderNodes(new NoOutputProgressMonitor(), nodeGrafx, snapshot, flags, nodeDetails, Collections.emptySet(), labelCache);
			long t4 = System.nanoTime();

			// Same steps as CompositeImageCanvas.paintImpl for the layers that have buffers.
			Image comp = composite.getImage();
			Graphics2D g = (Graphics2D) comp.getGraphics();
			g.setColor(Color.WHITE);
			g.fillRect(0, 0, transform.getPixelWidth(), transform.getPixelHeight());
			g.drawImage(edgeBuffer.getImage(), 0, 0, null);
			g.drawImage(nodeBuffer.getImage(), 0, 0, null);
			g.dispose();
			long t5 = System.nanoTime();
			int[] seqPixels = pixels(comp);
			
			// A pan reuses the snapshot (panning doesn't change the model) but queries a new area.
			float dx = area.width * 0.4f; // far enough that part of a fitted network leaves the view
			long q0 = System.nanoTime();
			snapshot.getSpacialIndex2D().queryOverlapNodes(area.x + dx, area.y, area.x + dx + area.width, area.y + area.height, null);
			snapshot.getSpacialIndex2D().queryOverlapEdges(area.x + dx, area.y, area.x + dx + area.width, area.y + area.height, null);
			long q1 = System.nanoTime();

			if (i >= 0) {
				tNodeQ[i] = t1 - t0;
				tEdgeQ[i] = t2 - t1;
				tEdges[i] = t3 - t2;
				tNodes[i] = t4 - t3;
				tComp[i] = t5 - t4;
				tFrame[i] = t5 - t0;
				tPanQ[i] = q1 - q0;
			}
			
			// Same frame with the edge layer (including its query) painted on a worker thread while this
			// thread paints nodes, as CompositeImageCanvas does when PARALLEL_LAYERS is on, and the edge layer
			// split across slices as EdgeCanvas does.
			CyNetworkViewSnapshot parSnapshot = view.createSnapshot();
			long p0 = System.nanoTime();
			RenderDetailFlags parFlags = RenderDetailFlags.create(parSnapshot, transform, lod, UpdateType.ALL_FULL);
			var edgeTask = CompletableFuture.runAsync(() -> {
				edgeGrafx.update(parFlags, true);
				int n = GraphRenderer.renderEdgesSliced(new NoOutputProgressMonitor(), slices, PaintExecutors.EDGE_SLICES,
						parSnapshot, parFlags, nodeDetails, edgeDetails, labelCache);
				var merge = new LayerCompositor();
				for (int k = 1; k < n; k++)
					merge.add(sliceBuffers[k].getImage());
				merge.composite(edgeBuffer.getImage(), null, PaintExecutors.EDGE_SLICES);
				slicesUsed[0] = n;
			}, PaintExecutors.LAYERS);
			nodeGrafx.update(parFlags, true);
			GraphRenderer.renderNodes(new NoOutputProgressMonitor(), nodeGrafx, parSnapshot, parFlags, nodeDetails, Collections.emptySet(), labelCache);
			edgeTask.join();
			long pc = System.nanoTime();
			// Composited in bands on several threads, as CompositeImageCanvas does.
			BufferedImage parComp = composite.getImage();
			new LayerCompositor().add(edgeBuffer.getImage()).add(nodeBuffer.getImage())
					.composite(parComp, Color.WHITE, PaintExecutors.LAYERS);
			long p1 = System.nanoTime();
			if (i >= 0) {
				tParFrame[i] = p1 - p0;
				tParComp[i] = p1 - pc;
			}
			maxPixelDiff = Math.max(maxPixelDiff, maxChannelDiff(seqPixels, pixels(parComp)));
		}

		return String.format(Locale.ROOT, "%-18s %8d %8d %10s %10s %10s %10s %10s %10s %10s %10s %10s%n",
				s.name, network.getNodeCount(), network.getEdgeCount(),
				ms(tNodeQ), ms(tEdgeQ), ms(tPanQ), ms(tEdges), ms(tNodes), ms(tComp), ms(tFrame), ms(tParComp), ms(tParFrame))
				+ String.format(Locale.ROOT, "%18s edge slices=%d, max channel difference from the sequential frame=%d%n", "", slicesUsed[0], maxPixelDiff);
	}

	/** Nodes on a jittered grid; each node links to a few nearby nodes, like a laid-out network. */
	private static List<CyNode> buildNetwork(Scenario s, CyNetwork network) {
		var rnd = new Random(SEED);
		int cols = columns(s);

		List<CyNode> nodes = new ArrayList<>(s.nodes);
		for (int i = 0; i < s.nodes; i++) {
			CyNode n = network.addNode();
			network.getRow(n).set(CyNetwork.NAME, "n" + i);
			nodes.add(n);
		}
		for (int i = 0; i < s.nodes; i++) {
			for (int k = 0; k < s.edgesPerNode; k++) {
				int dx = rnd.nextInt(7) - 3;
				int dy = rnd.nextInt(7) - 3;
				int j = i + dx + dy * cols;
				if (j == i || j < 0 || j >= s.nodes)
					j = (i + 1) % s.nodes;
				network.addEdge(nodes.get(i), nodes.get(j), true);
			}
		}
		return nodes;
	}

	private static int columns(Scenario s) {
		return (int) Math.ceil(Math.sqrt(s.nodes));
	}

	private static void styleNetwork(Scenario s, CyNetwork network, CyNetworkView view, List<CyNode> nodes) {
		var rnd = new Random(SEED + 1);
		int cols = columns(s);
		double spacing = 80.0;
		for (int i = 0; i < s.nodes; i++) {
			var nv = view.getNodeView(nodes.get(i));
			nv.setVisualProperty(NODE_X_LOCATION, (i % cols) * spacing + rnd.nextGaussian() * 15);
			nv.setVisualProperty(NODE_Y_LOCATION, (i / cols) * spacing + rnd.nextGaussian() * 15);
			if (s.labels)
				nv.setVisualProperty(NODE_LABEL, "n" + i);
		}
		for (CyEdge e : network.getEdgeList()) {
			var ev = view.getEdgeView(e);
			if (s.arrows)
				ev.setVisualProperty(EDGE_TARGET_ARROW_SHAPE, ArrowShapeVisualProperty.DELTA);
			if (s.labels)
				ev.setVisualProperty(EDGE_LABEL, "e");
		}
	}

	private static void fit(CyNetworkViewSnapshot snapshot, NetworkTransform transform, double zoom) {
		float[] mbr = new float[4];
		snapshot.getSpacialIndex2D().getMBR(mbr);
		double cx = (mbr[0] + mbr[2]) / 2.0;
		double cy = (mbr[1] + mbr[3]) / 2.0;
		double scale = Math.min(WIDTH / (double) (mbr[2] - mbr[0]), HEIGHT / (double) (mbr[3] - mbr[1])) * 0.98 * zoom;
		transform.setScaleFactorAndCenter(scale, cx, cy);
	}

	private static int[] pixels(Image image) {
		var buffered = (java.awt.image.BufferedImage) image;
		return buffered.getRGB(0, 0, buffered.getWidth(), buffered.getHeight(), null, 0, buffered.getWidth());
	}

	/** Largest difference in any colour channel of any pixel. Compositing edge slices can round differently. */
	private static int maxChannelDiff(int[] a, int[] b) {
		int max = 0;
		for (int i = 0; i < a.length; i++) {
			int x = a[i], y = b[i];
			if (x == y)
				continue;
			for (int shift = 0; shift < 32; shift += 8)
				max = Math.max(max, Math.abs(((x >>> shift) & 0xff) - ((y >>> shift) & 0xff)));
		}
		return max;
	}

	private static String ms(long[] nanos) {
		long[] sorted = nanos.clone();
		Arrays.sort(sorted);
		return String.format(Locale.ROOT, "%.1f", sorted[sorted.length / 2] / 1e6);
	}

}
