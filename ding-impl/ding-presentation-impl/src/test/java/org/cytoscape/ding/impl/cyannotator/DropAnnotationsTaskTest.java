package org.cytoscape.ding.impl.cyannotator;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.Point;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.List;

import javax.imageio.ImageIO;

import org.cytoscape.cg.model.CustomGraphicsManager;
import org.cytoscape.ding.impl.DRenderingEngine;
import org.cytoscape.ding.impl.DingRenderer;
import org.cytoscape.ding.impl.cyannotator.tasks.DropAnnotationsTask;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.view.presentation.annotations.ImageAnnotation;
import org.cytoscape.view.presentation.annotations.TextAnnotation;
import org.cytoscape.work.TaskMonitor;
import org.cytoscape.work.undo.UndoSupport;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** CYTOSCAPE-12850 */
public class DropAnnotationsTaskTest extends AbstractAnnotationTest {

	@Rule public TemporaryFolder tmp = new TemporaryFolder();
	
	private CyServiceRegistrar registrar;
	private DRenderingEngine re;
	private final TaskMonitor tm = mock(TaskMonitor.class);
	
	@Override
	@Before
	public void before() {
		super.before();
		
		try {
			var f = shapeFactory.getClass().getSuperclass().getDeclaredField("serviceRegistrar");
			f.setAccessible(true);
			registrar = (CyServiceRegistrar) f.get(shapeFactory);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
		
		when(registrar.getService(CustomGraphicsManager.class)).thenReturn(mock(CustomGraphicsManager.class));
		when(registrar.getService(UndoSupport.class)).thenReturn(mock(UndoSupport.class));
		re = registrar.getService(DingRenderer.class).getRenderingEngine(graphView);
	}
	
	@Test
	public void testText() throws Exception {
		new DropAnnotationsTask("  Hello\r\nWorld ", re, new Point(50, 60), registrar).run(tm);
		
		var a = (TextAnnotation) single();
		assertEquals(List.of("Hello", "World"), List.of(a.getText().split("\\\\n|\n")));
		assertCenter(a, 50, 60);
	}
	
	@Test
	public void testFiles() throws Exception {
		var png = tmp.newFile("a.PNG");
		ImageIO.write(new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB), "png", png);
		var svg = write("b.svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"30\" height=\"10\"><rect width=\"9\" height=\"9\"/></svg>");
		var txt = write("c.txt", "Some text");
		var sif = write("d.sif", "a pp b");
		
		new DropAnnotationsTask(List.of(png, svg, txt, sif), re, new Point(50, 60), registrar).run(tm);
		
		var annotations = annotationManager.getAnnotations(graphView);
		assertEquals(3, annotations.size());
		assertEquals(2, annotations.stream().filter(a -> a instanceof ImageAnnotation).count());
		assertEquals(1, annotations.stream().filter(a -> a instanceof TextAnnotation).count());
		assertEquals(3, re.getCyAnnotator().getAnnotationSelection().size());
		verify(tm).showMessage(eq(TaskMonitor.Level.WARN), contains("d.sif"));
	}
	
	@Test
	public void testInvalidFiles() throws Exception {
		assertRejected(write("network.sif", "a pp b"), "Network panel");
		assertRejected(write("fake.png", "not an image"), "not a valid image");
		assertRejected(write("fake.svg", "not an image"), "not a valid SVG");
		assertRejected(write("empty.txt", " \n"), "no text");
		assertRejected(write("long.txt", "a".repeat(5_001)), "too long");
		assertRejected(write("huge.txt", "a".repeat(50_000)), "too long");
		assertRejected(tmp.newFolder("folder.txt"), "only image");
		
		var latin1 = tmp.newFile("latin1.txt");
		Files.write(latin1.toPath(), new byte[] { 'a', (byte) 0xE9, 'b' });
		assertRejected(latin1, "UTF-8");
	}
	
	private void assertRejected(File file, String reason) {
		var e = assertThrows(IllegalArgumentException.class,
				() -> new DropAnnotationsTask(List.of(file), re, new Point(0, 0), registrar).run(tm));
		assertTrue(e.getMessage(), e.getMessage().contains(reason));
		assertTrue(annotationManager.getAnnotations(graphView).isEmpty());
	}
	
	private File write(String name, String s) throws Exception {
		return Files.writeString(tmp.newFile(name).toPath(), s).toFile();
	}
	
	private Object single() {
		var annotations = annotationManager.getAnnotations(graphView);
		assertEquals(1, annotations.size());
		
		return annotations.get(0);
	}
	
	private void assertCenter(Object a, int x, int y) {
		var bounds = ((org.cytoscape.ding.impl.cyannotator.annotations.DingAnnotation) a).getBounds();
		var p = re.getTransform().getNodeCoordinates(new Point(x, y));
		assertEquals(p.getX(), bounds.getCenterX(), 1.0);
		assertEquals(p.getY(), bounds.getCenterY(), 1.0);
	}
}
