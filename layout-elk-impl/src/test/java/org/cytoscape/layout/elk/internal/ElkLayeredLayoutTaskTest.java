package org.cytoscape.layout.elk.internal;

import static org.cytoscape.view.presentation.property.BasicVisualLexicon.EDGE_BEND;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_HEIGHT;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_WIDTH;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_X_LOCATION;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_Y_LOCATION;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.cytoscape.model.CyEdge;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.model.View;
import org.cytoscape.view.model.VisualLexicon;
import org.cytoscape.view.model.VisualProperty;
import org.cytoscape.view.presentation.RenderingEngineManager;
import org.cytoscape.view.presentation.property.BooleanVisualProperty;
import org.cytoscape.view.presentation.property.values.Bend;
import org.cytoscape.view.presentation.property.values.BendFactory;
import org.cytoscape.view.presentation.property.values.Handle;
import org.cytoscape.view.presentation.property.values.HandleFactory;
import org.cytoscape.work.TaskMonitor;
import org.junit.Test;

/**
 * Runs the real layout task against small in-memory stand-ins for the Cytoscape view model.
 * (Plain proxies rather than Mockito: the managed Mockito version predates current JDKs.)
 */
public class ElkLayeredLayoutTaskTest {

	/** Stand-in for Ding's EDGE_CURVED, which is not part of the API. */
	private static final VisualProperty<Boolean> EDGE_CURVED =
			new BooleanVisualProperty(true, "EDGE_CURVED", "Curved", CyEdge.class);

	@Test
	public void chainFlowsTopToBottomWithoutOverlap() {
		var g = new FakeGraph(6);
		g.edge(0, 1); g.edge(1, 2); g.edge(2, 3); g.edge(0, 4); g.edge(4, 3); g.edge(0, 5);

		g.layOut(new ElkLayeredLayoutContext(), g.allNodes());

		assertTrue(g.y(0) < g.y(1));
		assertTrue(g.y(1) < g.y(2));
		assertTrue(g.y(2) < g.y(3));
		assertTrue(g.y(4) < g.y(3));
		g.assertNoOverlap();
	}

	@Test
	public void leftToRightDirectionUsesX() {
		var g = new FakeGraph(3);
		g.edge(0, 1); g.edge(1, 2);

		var ctx = new ElkLayeredLayoutContext();
		ctx.direction = ElkLayeredLayoutContext.FlowDirection.RIGHT;
		g.layOut(ctx, g.allNodes());

		assertTrue(g.x(0) < g.x(1));
		assertTrue(g.x(1) < g.x(2));
	}

	@Test
	public void cyclesAreLaidOut() {
		var g = new FakeGraph(4);
		g.edge(0, 1); g.edge(1, 2); g.edge(2, 0); g.edge(2, 3);

		g.layOut(new ElkLayeredLayoutContext(), g.allNodes());

		g.assertNoOverlap();
	}

	@Test
	public void longEdgesGetBendsAndStraightRoutingClearsThem() {
		var g = new FakeGraph(5);
		// 0 -> 1 -> 2 -> 3 and a long edge 0 -> 3 that must pass layers 1 and 2, beside node 4
		g.edge(0, 1); g.edge(1, 2); g.edge(2, 3); int longEdge = g.edge(0, 3); g.edge(0, 4);

		var ctx = new ElkLayeredLayoutContext();
		ctx.edgeRouting = ElkLayeredLayoutContext.EdgeRoutingStyle.ORTHOGONAL;
		g.layOut(ctx, g.allNodes());
		assertFalse(g.handles(longEdge).isEmpty());

		ctx.edgeRouting = ElkLayeredLayoutContext.EdgeRoutingStyle.STRAIGHT;
		g.layOut(ctx, g.allNodes());
		assertTrue(g.handles(longEdge).isEmpty());
	}

	@Test
	public void orthogonalTurnsCurvingOffAndSplinesTurnItBackOn() {
		var g = new FakeGraph(3);
		int e = g.edge(0, 1); g.edge(1, 2);
		g.edgeViews.get(e).setVisualProperty(EDGE_CURVED, true);

		var ctx = new ElkLayeredLayoutContext();
		ctx.edgeRouting = ElkLayeredLayoutContext.EdgeRoutingStyle.ORTHOGONAL;
		g.layOut(ctx, g.allNodes());
		assertEquals(Boolean.FALSE, g.edgeViews.get(e).getVisualProperty(EDGE_CURVED));

		ctx.edgeRouting = ElkLayeredLayoutContext.EdgeRoutingStyle.POLYLINE;
		g.layOut(ctx, g.allNodes());
		assertEquals(Boolean.FALSE, g.edgeViews.get(e).getVisualProperty(EDGE_CURVED));

		ctx.edgeRouting = ElkLayeredLayoutContext.EdgeRoutingStyle.SPLINES;
		g.layOut(ctx, g.allNodes());
		assertEquals(Boolean.TRUE, g.edgeViews.get(e).getVisualProperty(EDGE_CURVED));
	}

	@Test
	public void edgesLeavingTheSelectionKeepTheirBends() {
		var g = new FakeGraph(4);
		g.edge(0, 1); g.edge(1, 2);
		int outside = g.edge(2, 3);
		Bend before = g.bend(outside);

		Set<View<CyNode>> selected = new LinkedHashSet<>(List.of(g.nodeViews.get(0), g.nodeViews.get(1), g.nodeViews.get(2)));
		g.layOut(new ElkLayeredLayoutContext(), selected);

		assertSame(before, g.bend(outside));
	}

	@Test
	public void validationRejectsBadValues() {
		var ctx = new ElkLayeredLayoutContext();
		assertEquals(org.cytoscape.work.TunableValidator.ValidationState.OK, ctx.getValidationState(new StringBuilder()));
		ctx.thoroughness = 0;
		assertEquals(org.cytoscape.work.TunableValidator.ValidationState.INVALID, ctx.getValidationState(new StringBuilder()));
	}

	// --- fakes -----------------------------------------------------------------------------

	private static final class FakeGraph {
		final List<CyNode> nodes = new ArrayList<>();
		final List<View<CyNode>> nodeViews = new ArrayList<>();
		final Map<CyNode, View<CyNode>> viewOf = new HashMap<>();
		final List<View<CyEdge>> edgeViews = new ArrayList<>();
		long nextSuid = 1;

		FakeGraph(int nodeCount) {
			for (int i = 0; i < nodeCount; i++) {
				CyNode n = model(CyNode.class, nextSuid++, Map.of());
				View<CyNode> v = view(n, 40.0 + 10 * (i % 3), 30.0);
				nodes.add(n);
				nodeViews.add(v);
				viewOf.put(n, v);
			}
		}

		int edge(int source, int target) {
			CyEdge e = model(CyEdge.class, nextSuid++, Map.of("getSource", nodes.get(source), "getTarget", nodes.get(target)));
			edgeViews.add(view(e, 0, 0));
			return edgeViews.size() - 1;
		}

		Set<View<CyNode>> allNodes() {
			return new LinkedHashSet<>(nodeViews);
		}

		void layOut(ElkLayeredLayoutContext ctx, Set<View<CyNode>> toLayOut) {
			CyNetwork network = proxy(CyNetwork.class, (p, m, a) -> switch (m.getName()) {
				case "getNodeCount" -> nodes.size();
				case "getEdgeCount" -> edgeViews.size();
				default -> basic(p, m.getName(), a, m.getReturnType());
			});
			CyNetworkView netView = proxy(CyNetworkView.class, (p, m, a) -> switch (m.getName()) {
				case "getEdgeViewsIterable", "getEdgeViews" -> edgeViews;
				case "getNodeViewsIterable", "getNodeViews" -> nodeViews;
				case "getNodeView" -> viewOf.get(a[0]);
				case "getModel" -> network;
				default -> basic(p, m.getName(), a, m.getReturnType());
			});
			HandleFactory handles = proxy(HandleFactory.class, (p, m, a) ->
					m.getName().equals("createHandle") ? handle((Double) a[2], (Double) a[3]) : basic(p, m.getName(), a, m.getReturnType()));
			BendFactory bends = proxy(BendFactory.class, (p, m, a) ->
					m.getName().equals("createBend") ? ElkLayeredLayoutTaskTest.bend() : basic(p, m.getName(), a, m.getReturnType()));
			VisualLexicon lexicon = proxy(VisualLexicon.class, (p, m, a) ->
					m.getName().equals("lookup") && a[0] == CyEdge.class && "edgeCurved".equalsIgnoreCase((String) a[1])
							? EDGE_CURVED : basic(p, m.getName(), a, m.getReturnType()));
			RenderingEngineManager renderingEngines = proxy(RenderingEngineManager.class, (p, m, a) ->
					m.getName().equals("getDefaultVisualLexicon") ? lexicon : basic(p, m.getName(), a, m.getReturnType()));
			CyServiceRegistrar registrar = proxy(CyServiceRegistrar.class, (p, m, a) -> {
				if (m.getName().equals("getService")) {
					if (a[0] == HandleFactory.class) return handles;
					if (a[0] == BendFactory.class) return bends;
					if (a[0] == RenderingEngineManager.class) return renderingEngines;
				}
				return basic(p, m.getName(), a, m.getReturnType());
			});
			TaskMonitor monitor = proxy(TaskMonitor.class, (p, m, a) -> basic(p, m.getName(), a, m.getReturnType()));

			new ElkLayeredLayoutTask("test", netView, toLayOut, ctx, null, null, registrar).doLayout(monitor);
		}

		double x(int i) { return nodeViews.get(i).getVisualProperty(NODE_X_LOCATION); }
		double y(int i) { return nodeViews.get(i).getVisualProperty(NODE_Y_LOCATION); }
		Bend bend(int edge) { return edgeViews.get(edge).getVisualProperty(EDGE_BEND); }
		List<Handle> handles(int edge) { return bend(edge).getAllHandles(); }

		void assertNoOverlap() {
			List<Rectangle2D> boxes = new ArrayList<>();
			for (var v : nodeViews) {
				double w = v.getVisualProperty(NODE_WIDTH), h = v.getVisualProperty(NODE_HEIGHT);
				boxes.add(new Rectangle2D.Double(v.getVisualProperty(NODE_X_LOCATION) - w / 2, v.getVisualProperty(NODE_Y_LOCATION) - h / 2, w, h));
			}
			for (int i = 0; i < boxes.size(); i++)
				for (int j = i + 1; j < boxes.size(); j++)
					assertFalse("nodes " + i + " and " + j + " overlap", boxes.get(i).intersects(boxes.get(j)));
		}
	}

	private static <M> View<M> view(M model, double width, double height) {
		Map<Object, Object> props = new HashMap<>();
		props.put(NODE_WIDTH, width);
		props.put(NODE_HEIGHT, height);
		props.put(NODE_X_LOCATION, 0.0);
		props.put(NODE_Y_LOCATION, 0.0);
		props.put(EDGE_BEND, bend());
		return proxy(View.class, (p, m, a) -> switch (m.getName()) {
			case "getModel" -> model;
			case "getVisualProperty" -> props.get(a[0]);
			case "setVisualProperty" -> { props.put(a[0], a[1]); yield null; }
			default -> basic(p, m.getName(), a, m.getReturnType());
		});
	}

	private static <T> T model(Class<T> type, long suid, Map<String, Object> values) {
		return proxy(type, (p, m, a) -> {
			if (m.getName().equals("getSUID")) return suid;
			if (values.containsKey(m.getName())) return values.get(m.getName());
			return basic(p, m.getName(), a, m.getReturnType());
		});
	}

	private static Bend bend() {
		List<Handle> list = new ArrayList<>();
		return proxy(Bend.class, (p, m, a) -> switch (m.getName()) {
			case "insertHandleAt" -> { list.add(Math.min((Integer) a[0], list.size()), (Handle) a[1]); yield null; }
			case "getAllHandles" -> list;
			default -> basic(p, m.getName(), a, m.getReturnType());
		});
	}

	private static Handle handle(double x, double y) {
		return proxy(Handle.class, (p, m, a) ->
				m.getName().equals("calculateHandleLocation") ? new Point2D.Double(x, y) : basic(p, m.getName(), a, m.getReturnType()));
	}

	@SuppressWarnings("unchecked")
	private static <T> T proxy(Class<T> type, InvocationHandler handler) {
		return (T) Proxy.newProxyInstance(ElkLayeredLayoutTaskTest.class.getClassLoader(), new Class<?>[] { type }, handler);
	}

	private static Object basic(Object proxy, String method, Object[] args, Class<?> returnType) {
		switch (method) {
			case "hashCode": return System.identityHashCode(proxy);
			case "equals": return proxy == args[0];
			case "toString": return "fake";
		}
		if (returnType == boolean.class) return false;
		if (returnType == int.class) return 0;
		if (returnType == long.class) return 0L;
		if (returnType == double.class) return 0.0;
		return null;
	}
}
