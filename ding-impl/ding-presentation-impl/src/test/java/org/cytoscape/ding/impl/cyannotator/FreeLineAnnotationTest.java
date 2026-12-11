package org.cytoscape.ding.impl.cyannotator;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.HashMap;
import java.util.Map;

import org.cytoscape.ding.impl.cyannotator.annotations.ArrowAnnotationImpl;
import org.cytoscape.ding.impl.cyannotator.create.ArrowAnnotationFactory;
import org.cytoscape.view.presentation.annotations.ArrowAnnotation;
import org.cytoscape.view.presentation.annotations.ArrowAnnotation.ArrowEnd;
import org.cytoscape.view.presentation.annotations.ShapeAnnotation;
import org.junit.Before;
import org.junit.Test;

/** Arrow annotations that start at a point rather than at an annotation (free lines). */
public class FreeLineAnnotationTest extends AbstractAnnotationTest {

	private static final double EPS = 1e-9;

	private ArrowAnnotationFactory arrowFactory;

	@Override
	@Before
	public void before() {
		super.before();
		arrowFactory = new ArrowAnnotationFactory(registrarFor());
	}

	private org.cytoscape.service.util.CyServiceRegistrar registrarFor() {
		// reuse the registrar the shape factory was built with
		try {
			var f = shapeFactory.getClass().getSuperclass().getDeclaredField("serviceRegistrar");
			f.setAccessible(true);
			return (org.cytoscape.service.util.CyServiceRegistrar) f.get(shapeFactory);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private ArrowAnnotationImpl line(double x1, double y1, double x2, double y2) {
		Map<String, String> args = new HashMap<>();
		args.put("sourcePoint", x1 + "," + y1);
		args.put("targetPoint", x2 + "," + y2);
		args.put("targetType", "5"); // ArrowType.NONE
		var a = (ArrowAnnotationImpl) arrowFactory.createAnnotation(ArrowAnnotation.class, graphView, args);
		annotationManager.addAnnotation(a);
		return a;
	}

	private static void assertPoint(double x, double y, Object p) {
		assertTrue(String.valueOf(p), p instanceof Point2D);
		assertEquals(x, ((Point2D) p).getX(), 1e-6);
		assertEquals(y, ((Point2D) p).getY(), 1e-6);
	}

	@Test
	public void testCreatedFromPoints() {
		var a = line(10, 20, 110, 70);
		assertNull(a.getSource());
		assertTrue(a.hasSourcePoint());
		assertPoint(10, 20, a.getSourcePoint());
		assertPoint(110, 70, a.getTarget());

		Rectangle2D b = a.getBounds();
		assertTrue(b.contains(10, 20) && b.contains(110, 70));
	}

	@Test
	public void testSavedAndLoaded() {
		var a = line(10, 20, 110, 70);
		var args = a.getArgMap();
		assertEquals("10.0,20.0", args.get("sourcePoint"));
		assertEquals("110.0,70.0", args.get("targetPoint"));
		assertFalse(args.containsKey("sourceAnnotation"));

		var copy = (ArrowAnnotationImpl) arrowFactory.createAnnotation(ArrowAnnotation.class, graphView, args);
		assertPoint(10, 20, copy.getSourcePoint());
		assertPoint(110, 70, copy.getTarget());
		assertEquals(a.getBounds(), copy.getBounds());
	}

	@Test
	public void testMoveMovesBothEnds() {
		var a = line(10, 20, 110, 70);
		a.setLocation(a.getX() + 5, a.getY() - 8);
		a.update();
		assertPoint(15, 12, a.getSourcePoint());
		assertPoint(115, 62, a.getTarget());

		a.moveAnnotation(new Point2D.Double(a.getX() + 1, a.getY() + 1));
		assertPoint(16, 13, a.getSourcePoint());
		assertPoint(116, 63, a.getTarget());
	}

	@Test
	public void testResizeScalesEnds() {
		var a = line(0, 0, 100, 50);
		a.saveBounds();
		var from = new Rectangle2D.Double(0, 0, 100, 50);
		var to = new Rectangle2D.Double(0, 0, 200, 150);
		a.resizeAnnotationRelative(from, to);
		assertPoint(0, 0, a.getSourcePoint());
		assertPoint(200, 150, a.getTarget());
	}

	@Test
	public void testRotateTurnsAboutTheMiddle() {
		var a = line(0, 0, 100, 0);
		a.setRotation(90);
		// centre is (50, 0); a quarter turn makes the line vertical
		assertPoint(50, -50, a.getSourcePoint());
		assertPoint(50, 50, a.getTarget());
		assertEquals(a.getBounds(), a.getRotatedBounds());
	}

	@Test
	public void testHorizontalLineStillHasHeight() {
		var a = line(0, 10, 100, 10);
		assertTrue(a.getBounds().getHeight() > 0);
	}

	@Test
	public void testSwitchingBetweenAnnotationAndPoint() {
		ShapeAnnotation shape = createShapeAnnotation();
		annotationManager.addAnnotation(shape);

		var a = line(10, 20, 110, 70);
		a.setSource(shape);
		assertSame(shape, a.getSource());
		assertNull(a.getSourcePoint());
		assertTrue(shape.getArrows().contains(a));

		a.setSourcePoint(new Point2D.Double(1, 2));
		assertNull(a.getSource());
		assertPoint(1, 2, a.getSourcePoint());
		assertFalse(shape.getArrows().contains(a));

		// setSource(null) detaches an annotation but keeps the point
		a.setSource(null);
		assertNotNull(a.getSourcePoint());
	}

	@Test
	public void testArrowheadsStillWork() {
		var a = line(0, 0, 100, 0);
		a.setArrowType(ArrowEnd.TARGET, "Open Arrow");
		a.setArrowType(ArrowEnd.SOURCE, "Circle");
		assertEquals("Open Arrow", a.getArrowType(ArrowEnd.TARGET));
		assertEquals("Circle", a.getArrowType(ArrowEnd.SOURCE));
		assertPoint(0, 0, a.getSourcePoint());
		assertPoint(100, 0, a.getTarget());
	}
}
