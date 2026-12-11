package org.cytoscape.ding;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.awt.BasicStroke;
import java.awt.Shape;
import java.awt.geom.Rectangle2D;
import java.util.Locale;

import org.cytoscape.graph.render.immed.GraphGraphics;
import org.cytoscape.graph.render.immed.nodeshape.PolygonNodeShape;
import org.cytoscape.model.CyNode;
import org.cytoscape.view.presentation.property.NodeShapeVisualProperty;
import org.cytoscape.view.presentation.property.values.NodeShape;
import org.junit.Test;

public class DNodeShapeTest {

	private static final NodeShape[] NEW_SHAPES = {
		NodeShapeVisualProperty.ROUND_TRIANGLE, NodeShapeVisualProperty.ROUND_DIAMOND,
		NodeShapeVisualProperty.PENTAGON, NodeShapeVisualProperty.ROUND_PENTAGON,
		NodeShapeVisualProperty.ROUND_HEXAGON, NodeShapeVisualProperty.HEPTAGON,
		NodeShapeVisualProperty.ROUND_HEPTAGON, NodeShapeVisualProperty.ROUND_OCTAGON,
		NodeShapeVisualProperty.TAG, NodeShapeVisualProperty.ROUND_TAG,
	};

	@Test
	public void testNewShapesHaveRendererShapes() {
		for (NodeShape shape : NEW_SHAPES) {
			DNodeShape d = DNodeShape.getDShape(shape);
			assertEquals(shape.getSerializableString(), d.getSerializableString());
			assertEquals(shape.getDisplayName(), d.getDisplayName());
			assertNotNull(shape.getDisplayName(), d.getShape());
		}
	}

	@Test
	public void testCytoscapeJsNamesParse() {
		NodeShapeVisualProperty vp = new NodeShapeVisualProperty(NodeShapeVisualProperty.ELLIPSE, "NODE_SHAPE",
				"Shape", CyNode.class);
		for (NodeShape shape : NEW_SHAPES) {
			String cyjs = shape.getSerializableString().toLowerCase(Locale.ROOT).replace('_', '-');
			assertSame(cyjs, shape, vp.parseSerializableString(cyjs));
			assertSame(shape, vp.parseSerializableString(shape.getSerializableString()));
		}
		assertSame(NodeShapeVisualProperty.ROUND_RECTANGLE, vp.parseSerializableString("round-rectangle"));
		assertSame(NodeShapeVisualProperty.ROUND_RECTANGLE, vp.parseSerializableString("roundrectangle"));
		assertSame(NodeShapeVisualProperty.PARALLELOGRAM, vp.parseSerializableString("rhomboid"));
	}

	@Test
	public void testPolygonsFitTheirBoundsAndMeetEdges() {
		float[][] boxes = { { 10, 20, 130, 140 }, { 0, 0, 180, 70 }, { 0, 0, 40, 200 }, { 0, 0, 4, 4 } };
		float[] out = new float[2];

		for (NodeShape shape : NEW_SHAPES) {
			byte type = DNodeShape.getDShape(shape).getNativeShape();
			org.cytoscape.graph.render.immed.nodeshape.NodeShape ns = nodeShape(type);
			assertTrue(shape.getDisplayName(), ns instanceof PolygonNodeShape);

			for (float[] b : boxes) {
				Shape s = ns.getShape(b[0], b[1], b[2], b[3]);
				Rectangle2D r = s.getBounds2D();
				String msg = shape.getDisplayName() + " in " + b[2] + "x" + b[3];
				assertTrue(msg, r.getMinX() >= b[0] - 1e-3 && r.getMaxX() <= b[2] + 1e-3);
				assertTrue(msg, r.getMinY() >= b[1] - 1e-3 && r.getMaxY() <= b[3] + 1e-3);

				// edges are found on curves flattened to within 0.05, so allow a little more than that
				Shape outline = new BasicStroke(Math.max(0.2f, (b[2] - b[0]) / 100f)).createStrokedShape(s);
				float cx = (b[0] + b[2]) / 2, cy = (b[1] + b[3]) / 2;
				for (int k = 0; k < 16; k++) {
					double a = k * Math.PI / 8 + 0.1;
					float px = (float) (cx + 1000 * Math.cos(a));
					float py = (float) (cy + 1000 * Math.sin(a));
					assertTrue(msg + " edge " + k, ns.computeEdgeIntersection(b[0], b[1], b[2], b[3], px, py, out));
					assertTrue(msg + " edge " + k + " at " + out[0] + "," + out[1], outline.contains(out[0], out[1]));
				}
			}
		}
	}

	@Test
	public void testRegularPolygonFillsBox() {
		for (int sides = 3; sides <= 8; sides++) {
			double[] p = PolygonNodeShape.regularPolygon(sides);
			double minX = 9, maxX = -9, minY = 9, maxY = -9;
			for (int i = 0; i < p.length; i += 2) {
				minX = Math.min(minX, p[i]); maxX = Math.max(maxX, p[i]);
				minY = Math.min(minY, p[i + 1]); maxY = Math.max(maxY, p[i + 1]);
			}
			assertEquals(-1, minX, 1e-9); assertEquals(1, maxX, 1e-9);
			assertEquals(-1, minY, 1e-9); assertEquals(1, maxY, 1e-9);
		}
	}

	@SuppressWarnings("unchecked")
	private static org.cytoscape.graph.render.immed.nodeshape.NodeShape nodeShape(byte type) {
		try {
			var f = GraphGraphics.class.getDeclaredField("nodeShapes");
			f.setAccessible(true);
			return ((java.util.Map<Byte, org.cytoscape.graph.render.immed.nodeshape.NodeShape>) f.get(null)).get(type);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}
}
