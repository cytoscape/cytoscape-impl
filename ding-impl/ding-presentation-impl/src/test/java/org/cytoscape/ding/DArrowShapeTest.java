package org.cytoscape.ding;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.awt.geom.Rectangle2D;

import org.cytoscape.graph.render.immed.GraphGraphics;
import org.cytoscape.model.CyEdge;
import org.cytoscape.view.presentation.property.ArrowShapeVisualProperty;
import org.cytoscape.view.presentation.property.values.ArrowShape;
import org.junit.Test;

public class DArrowShapeTest {

	private static final ArrowShape[] MIM = {
		ArrowShapeVisualProperty.MIM_CLEAVAGE, ArrowShapeVisualProperty.MIM_BRANCHING_LEFT,
		ArrowShapeVisualProperty.MIM_BRANCHING_RIGHT, ArrowShapeVisualProperty.MIM_TRANSCRIPTION_TRANSLATION,
	};

	@Test
	public void testMimArrowsAreDrawn() {
		var shapes = GraphGraphics.getArrowShapes();

		for (var a : MIM) {
			var s = shapes.get(a);
			assertNotNull(a.getDisplayName(), s);
			assertTrue(a.getDisplayName(), a.isFilled());

			// The glyph sits at the end of the edge: no further than the node (x = 0)
			// and on the edge side of it
			Rectangle2D b = s.getBounds2D();
			assertTrue(a.getDisplayName() + " " + b, b.getMaxX() <= 0.2);
			assertTrue(a.getDisplayName() + " " + b, b.getMinX() >= -3.5);
			assertTrue(a.getDisplayName() + " " + b, b.getWidth() > 0.5 || b.getHeight() > 0.5);

			var d = DArrowShape.parseArrowText(a.getSerializableString());
			assertSame(a, d.getPresentationShape());
			assertEquals(a.getDisplayName(), d.getDisplayName());
		}

		// left and right branch off to opposite sides
		var left = shapes.get(ArrowShapeVisualProperty.MIM_BRANCHING_LEFT).getBounds2D();
		var right = shapes.get(ArrowShapeVisualProperty.MIM_BRANCHING_RIGHT).getBounds2D();
		assertTrue(left.getCenterY() * right.getCenterY() < 0);
	}

	@Test
	public void testMimNamesParse() {
		var vp = new ArrowShapeVisualProperty(ArrowShapeVisualProperty.NONE, "EDGE_TARGET_ARROW_SHAPE", "Arrow",
				CyEdge.class);

		for (var a : MIM) {
			assertSame(a, vp.parseSerializableString(a.getSerializableString()));
			// GPML names, as PathVisio and WikiPathways write them
			var gpml = a.getSerializableString().toLowerCase().replace('_', '-');
			assertSame(gpml, a, vp.parseSerializableString(gpml));
		}
	}
}
