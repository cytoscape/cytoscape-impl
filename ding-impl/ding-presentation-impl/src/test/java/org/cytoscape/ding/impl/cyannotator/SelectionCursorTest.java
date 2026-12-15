package org.cytoscape.ding.impl.cyannotator;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Component;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.event.FocusEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;

import javax.swing.JPanel;

import org.cytoscape.ding.DVisualLexicon;
import org.cytoscape.ding.impl.DingRenderer;
import org.cytoscape.ding.impl.InputHandlerGlassPane;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.util.swing.IconManager;
import org.junit.Before;
import org.junit.Test;

/** CYTOSCAPE-11659: the cursor shows when dragging will select instead of pan. */
public class SelectionCursorTest extends AbstractAnnotationTest {

	private static final int SHIFT = InputEvent.SHIFT_DOWN_MASK;
	private static final int BUTTON = InputEvent.BUTTON1_DOWN_MASK;
	
	private JPanel container;
	private InputHandlerGlassPane pane;
	
	@Override
	@Before
	public void before() {
		super.before();
		
		final CyServiceRegistrar registrar;
		
		try {
			var f = shapeFactory.getClass().getSuperclass().getDeclaredField("serviceRegistrar");
			f.setAccessible(true);
			registrar = (CyServiceRegistrar) f.get(shapeFactory);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
		
		var iconManager = mock(IconManager.class);
		when(iconManager.getIconFont(anyFloat())).thenReturn(new Font(Font.DIALOG, Font.PLAIN, 12));
		when(registrar.getService(IconManager.class)).thenReturn(iconManager);
		
		pane = registrar.getService(DingRenderer.class).getRenderingEngine(graphView).getInputHandlerGlassPane();
		pane.setSize(200, 200);
		graphView.setVisualProperty(DVisualLexicon.NETWORK_EDGE_SELECTION, false); // The level of detail is not mocked
		container = new JPanel(null);
		container.setName("__CyNetworkView_" + graphView.getSUID());
		container.add(pane);
	}
	
	@Test
	public void testKeys() {
		assertCursor(Cursor.DEFAULT_CURSOR);
		key(KeyEvent.KEY_PRESSED, SHIFT);
		assertCursor(Cursor.CROSSHAIR_CURSOR);
		key(KeyEvent.KEY_RELEASED, 0);
		assertCursor(Cursor.DEFAULT_CURSOR);
	}
	
	@Test
	public void testMouseMovedWithoutFocus() {
		mouse(MouseEvent.MOUSE_MOVED, 10, SHIFT);
		assertCursor(Cursor.CROSSHAIR_CURSOR);
		mouse(MouseEvent.MOUSE_MOVED, 11, 0);
		assertCursor(Cursor.DEFAULT_CURSOR);
	}
	
	@Test
	public void testLeavingTheViewResetsCursor() {
		key(KeyEvent.KEY_PRESSED, SHIFT);
		mouse(MouseEvent.MOUSE_EXITED, 10, SHIFT);
		assertCursor(Cursor.DEFAULT_CURSOR);
		
		key(KeyEvent.KEY_PRESSED, SHIFT);
		// The component is not displayed, so a dispatched focus event would be ignored
		for (var l : pane.getFocusListeners())
			l.focusLost(new FocusEvent(pane, FocusEvent.FOCUS_LOST));
		assertCursor(Cursor.DEFAULT_CURSOR);
	}
	
	@Test
	public void testDragSelection() {
		mouse(MouseEvent.MOUSE_MOVED, 10, SHIFT);
		mouse(MouseEvent.MOUSE_PRESSED, 10, SHIFT | BUTTON);
		assertCursor(Cursor.CROSSHAIR_CURSOR);
		// Releasing the key doesn't cancel the selection
		key(KeyEvent.KEY_RELEASED, 0);
		mouse(MouseEvent.MOUSE_DRAGGED, 50, BUTTON);
		assertCursor(Cursor.CROSSHAIR_CURSOR);
		mouse(MouseEvent.MOUSE_RELEASED, 50, 0);
		assertCursor(Cursor.DEFAULT_CURSOR);
		// The key is still down after another selection
		mouse(MouseEvent.MOUSE_PRESSED, 10, SHIFT | BUTTON);
		mouse(MouseEvent.MOUSE_RELEASED, 50, SHIFT);
		mouse(MouseEvent.MOUSE_MOVED, 51, SHIFT);
		assertCursor(Cursor.CROSSHAIR_CURSOR);
	}
	
	private void assertCursor(int type) {
		assertEquals(type, container.getCursor().getType());
	}
	
	private void key(int id, int modifiers) {
		var e = new KeyEvent(pane, id, 0, modifiers, KeyEvent.VK_SHIFT, KeyEvent.CHAR_UNDEFINED);
		for (var l : pane.getKeyListeners()) {
			if (id == KeyEvent.KEY_PRESSED)
				l.keyPressed(e);
			else
				l.keyReleased(e);
		}
	}
	
	private void mouse(int id, int xy, int modifiers) {
		int button = id == MouseEvent.MOUSE_PRESSED || id == MouseEvent.MOUSE_RELEASED ? MouseEvent.BUTTON1 : 0;
		((Component) pane).dispatchEvent(new MouseEvent(pane, id, 0, modifiers, xy, xy, button == 0 ? 0 : 1, false, button));
	}
}
