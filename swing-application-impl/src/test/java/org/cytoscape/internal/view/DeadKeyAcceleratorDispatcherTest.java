package org.cytoscape.internal.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;

import org.junit.Test;

/** CYTOSCAPE-12863: Option shortcuts whose key press macOS swallows. */
public class DeadKeyAcceleratorDispatcherTest {

	private static final int ALT = InputEvent.ALT_DOWN_MASK;

	private static AtomicInteger bindOptionN(JComponent c) {
		var count = new AtomicInteger();
		c.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_N, ALT), "selectAllNodes");
		c.getActionMap().put("selectAllNodes", new AbstractAction() {
			@Override
			public void actionPerformed(ActionEvent e) {
				count.incrementAndGet();
			}
		});
		return count;
	}

	private static KeyEvent key(JComponent c, int id, int mods, int code) {
		return new KeyEvent(c, id, System.currentTimeMillis(), mods, code, KeyEvent.CHAR_UNDEFINED);
	}

	@Test
	public void testSwallowedPressIsReplayed() {
		var panel = new JPanel();
		var count = bindOptionN(panel);
		var dispatcher = new DeadKeyAcceleratorDispatcher();

		// What macOS sends for the first Option-N: Option press, N release, no N press
		assertFalse(dispatcher.dispatchKeyEvent(key(panel, KeyEvent.KEY_PRESSED, ALT, KeyEvent.VK_ALT)));
		assertFalse(dispatcher.dispatchKeyEvent(key(panel, KeyEvent.KEY_RELEASED, ALT, KeyEvent.VK_N)));
		assertEquals(1, count.get());
	}

	@Test
	public void testNormalPressIsNotReplayed() {
		var panel = new JPanel();
		var count = bindOptionN(panel);
		var dispatcher = new DeadKeyAcceleratorDispatcher();

		dispatcher.dispatchKeyEvent(key(panel, KeyEvent.KEY_PRESSED, ALT, KeyEvent.VK_N));
		dispatcher.dispatchKeyEvent(key(panel, KeyEvent.KEY_RELEASED, ALT, KeyEvent.VK_N));
		assertEquals(0, count.get()); // The real press was delivered by Swing itself, not by us
	}

	@Test
	public void testOnlyOptionWithoutCmdOrControl() {
		var panel = new JPanel();
		var dispatcher = new DeadKeyAcceleratorDispatcher();
		var count = bindOptionN(panel);

		dispatcher.dispatchKeyEvent(key(panel, KeyEvent.KEY_RELEASED, 0, KeyEvent.VK_N));
		dispatcher.dispatchKeyEvent(key(panel, KeyEvent.KEY_RELEASED, ALT | InputEvent.META_DOWN_MASK, KeyEvent.VK_N));
		dispatcher.dispatchKeyEvent(key(panel, KeyEvent.KEY_RELEASED, ALT, KeyEvent.VK_ALT));
		assertEquals(0, count.get());
	}

	@Test
	public void testTextComponentsAreLeftAlone() {
		var field = new JTextField();
		var count = bindOptionN(field);
		var dispatcher = new DeadKeyAcceleratorDispatcher();

		// In a text field the first Option-N starts an accent (ñ), so nothing is replayed
		dispatcher.dispatchKeyEvent(key(field, KeyEvent.KEY_RELEASED, ALT, KeyEvent.VK_N));
		assertEquals(0, count.get());
		assertFalse(DeadKeyAcceleratorDispatcher.acceptsKeyEvents(field));
		assertTrue(DeadKeyAcceleratorDispatcher.acceptsKeyEvents(new JPanel()));
	}
}
