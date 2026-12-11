package org.cytoscape.ding.impl.cyannotator;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.Mockito.mock;

import java.awt.Color;
import java.awt.geom.Point2D;

import org.cytoscape.ding.impl.cyannotator.create.ArrowAnnotationFactory;
import org.cytoscape.ding.impl.cyannotator.tasks.AddAnnotationCommandTask;
import org.cytoscape.ding.impl.cyannotator.tasks.ArrowAnnotationTunables;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.view.model.View;
import org.cytoscape.view.presentation.annotations.Annotation;
import org.cytoscape.view.presentation.annotations.ArrowAnnotation;
import org.cytoscape.view.presentation.annotations.ArrowAnnotation.ArrowEnd;
import org.cytoscape.work.TaskMonitor;
import org.junit.Before;
import org.junit.Test;

/** The "annotation add arrow" and "annotation update arrow" commands (also used by cyREST). */
public class ArrowAnnotationCommandTest extends AbstractAnnotationTest {

	private final TaskMonitor tm = mock(TaskMonitor.class);
	private ArrowAnnotationFactory arrowFactory;

	@Override
	@Before
	public void before() {
		super.before();
		try {
			var f = shapeFactory.getClass().getSuperclass().getDeclaredField("serviceRegistrar");
			f.setAccessible(true);
			arrowFactory = new ArrowAnnotationFactory((org.cytoscape.service.util.CyServiceRegistrar) f.get(shapeFactory));
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private AddAnnotationCommandTask addTask() {
		var task = new AddAnnotationCommandTask(annotationManager, arrowFactory);
		task.view = graphView;
		return task;
	}

	private static ArrowAnnotation result(AddAnnotationCommandTask task) {
		return (ArrowAnnotation) task.getResults(Annotation.class);
	}

	@Test
	public void testAddFreeLine() throws Exception {
		var task = addTask();
		task.arrowTunables.sourceX = 10.0;
		task.arrowTunables.sourceY = 20.0;
		task.arrowTunables.targetX = 110.0;
		task.arrowTunables.targetY = 70.0;
		task.arrowTunables.targetArrow = "No Arrow";
		task.arrowTunables.lineColor = "#FF0000";
		task.arrowTunables.lineWidth = 3.0;
		task.arrowTunables.newName = "Line 1";
		task.run(tm);

		var arrow = result(task);
		assertTrue(annotationManager.getAnnotations(graphView).contains(arrow));
		assertNull(arrow.getSource());
		assertEquals(new Point2D.Double(10, 20), arrow.getSourcePoint());
		assertEquals(new Point2D.Double(110, 70), arrow.getTarget());
		assertEquals("No Arrow", arrow.getArrowType(ArrowEnd.TARGET));
		assertEquals("No Arrow", arrow.getArrowType(ArrowEnd.SOURCE));
		assertEquals(Color.RED, arrow.getLineColor());
		assertEquals(3.0, arrow.getLineWidth(), 1e-9);
		assertEquals("Line 1", arrow.getName());
	}

	@Test
	public void testAddDefaultsToOpenArrow() throws Exception {
		var task = addTask();
		task.arrowTunables.sourceX = 0.0;
		task.arrowTunables.sourceY = 0.0;
		task.arrowTunables.targetX = 50.0;
		task.arrowTunables.targetY = 0.0;
		task.run(tm);
		assertEquals("Open Arrow", result(task).getArrowType(ArrowEnd.TARGET));
	}

	@Test
	public void testAddFromAnnotationToNode() throws Exception {
		var shape = createShapeAnnotation("Box", 0, Annotation.FOREGROUND);
		annotationManager.addAnnotation(shape);

		CyNetwork net = graphView.getModel();
		CyNode node = net.addNode();
		net.getRow(node).set(CyNetwork.NAME, "TP53");
		// The test view isn't told about nodes added after it was made, so add the node view directly
		graphView.getClass().getMethod("addNode", CyNode.class).invoke(graphView, node);

		var task = addTask();
		task.arrowTunables.sourceAnnotation = "Box";
		task.arrowTunables.targetNode = "TP53";
		task.arrowTunables.targetArrow = "closed"; // the constant name works too
		task.run(tm);

		var arrow = result(task);
		assertSame(shape, arrow.getSource());
		assertTrue(shape.getArrows().contains(arrow));
		assertTrue(arrow.getTarget() instanceof View);
		assertEquals(node, ((View<?>) arrow.getTarget()).getModel());
		assertEquals("Closed Arrow", arrow.getArrowType(ArrowEnd.TARGET));
	}

	@Test
	public void testUpdateMovesEnds() throws Exception {
		var task = addTask();
		task.arrowTunables.sourceX = 0.0;
		task.arrowTunables.sourceY = 0.0;
		task.arrowTunables.targetX = 50.0;
		task.arrowTunables.targetY = 0.0;
		task.run(tm);
		var arrow = result(task);

		var shape = createShapeAnnotation("Box", 0, Annotation.FOREGROUND);
		annotationManager.addAnnotation(shape);

		// move only the target's y, then attach the source to the shape
		var update = new ArrowAnnotationTunables();
		update.targetY = 40.0;
		update.sourceAnnotation = shape.getUUID().toString();
		update.sourceArrow = "Circle";
		update.update(tm, arrow, graphView, annotationManager);

		assertEquals(new Point2D.Double(50, 40), arrow.getTarget());
		assertSame(shape, arrow.getSource());
		assertNull(arrow.getSourcePoint());
		assertEquals("Circle", arrow.getArrowType(ArrowEnd.SOURCE));

		// and back to a point
		update = new ArrowAnnotationTunables();
		update.sourceX = 5.0;
		update.sourceY = 6.0;
		update.update(tm, arrow, graphView, annotationManager);
		assertNull(arrow.getSource());
		assertEquals(new Point2D.Double(5, 6), arrow.getSourcePoint());
		assertTrue(!shape.getArrows().contains(arrow));
	}

	@Test
	public void testErrors() throws Exception {
		expectError("Give sourceAnnotation", t -> { t.arrowTunables.targetX = 1.0; t.arrowTunables.targetY = 1.0; });
		expectError("Give targetAnnotation", t -> { t.arrowTunables.sourceX = 1.0; t.arrowTunables.sourceY = 1.0; });
		expectError("Can't find an annotation", t -> {
			t.arrowTunables.sourceAnnotation = "nothing";
			t.arrowTunables.targetX = 1.0; t.arrowTunables.targetY = 1.0;
		});
		expectError("Can't find a node", t -> {
			t.arrowTunables.sourceX = 1.0; t.arrowTunables.sourceY = 1.0;
			t.arrowTunables.targetNode = "nothing";
		});
		expectError("not an arrowhead", t -> {
			t.arrowTunables.sourceX = 1.0; t.arrowTunables.sourceY = 1.0;
			t.arrowTunables.targetX = 1.0; t.arrowTunables.targetY = 1.0;
			t.arrowTunables.targetArrow = "Banana";
		});
		// nothing half-made is left behind
		assertTrue(annotationManager.getAnnotations(graphView).isEmpty());
	}

	private void expectError(String message, java.util.function.Consumer<AddAnnotationCommandTask> setup) throws Exception {
		var task = addTask();
		setup.accept(task);
		try {
			task.run(tm);
			fail("expected an error containing: " + message);
		} catch (IllegalArgumentException e) {
			assertTrue(e.getMessage(), e.getMessage().contains(message));
		}
	}
}
