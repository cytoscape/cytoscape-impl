package org.cytoscape.internal.view;

import java.awt.Component;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.HashSet;
import java.util.Set;

import javax.swing.text.JTextComponent;

/*
 * #%L
 * Cytoscape Swing Application Impl (swing-application-impl)
 * $Id:$
 * $HeadURL:$
 * %%
 * Copyright (C) 2006 - 2026 The Cytoscape Consortium
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as 
 * published by the Free Software Foundation, either version 2.1 of the 
 * License, or (at your option) any later version.
 * 
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Lesser Public License for more details.
 * 
 * You should have received a copy of the GNU General Lesser Public 
 * License along with this program.  If not, see
 * <http://www.gnu.org/licenses/lgpl-2.1.html>.
 * #L%
 */

/**
 * Works around Option key shortcuts that need two presses on macOS (CYTOSCAPE-12863).
 * <p>
 * On a Mac, Option-E, Option-N, Option-I, Option-U and Option-` are dead keys: they start an
 * accented character. macOS's text input takes the first press of one of them, so Java gets
 * the key release but never the key press, and a menu shortcut such as Option-N
 * ("Select All Nodes") only works on the second press.
 * <p>
 * When an Option key is released without its press having been seen, and the key went to a
 * component that doesn't take text input, this replays the missing press. The press then goes
 * through the normal Swing key bindings, so menu shortcuts work on the first press. Text
 * components are left alone, so typing accented characters still works.
 */
public class DeadKeyAcceleratorDispatcher implements KeyEventDispatcher {

	/** Key codes whose press has been seen and whose release hasn't yet. */
	private final Set<Integer> pressedKeys = new HashSet<>();

	@Override
	public boolean dispatchKeyEvent(KeyEvent e) {
		int code = e.getKeyCode();

		if (code == KeyEvent.VK_UNDEFINED)
			return false;

		if (e.getID() == KeyEvent.KEY_PRESSED) {
			pressedKeys.add(code);
		} else if (e.getID() == KeyEvent.KEY_RELEASED) {
			boolean pressSeen = pressedKeys.remove(code);

			if (!pressSeen && isSwallowedOptionKey(e))
				replayPress(e);
		}

		return false; // Let the event continue as usual
	}

	private static boolean isSwallowedOptionKey(KeyEvent e) {
		int mods = e.getModifiersEx();

		if ((mods & InputEvent.ALT_DOWN_MASK) == 0)
			return false;
		if ((mods & (InputEvent.META_DOWN_MASK | InputEvent.CTRL_DOWN_MASK)) != 0)
			return false; // Not a dead key: macOS doesn't start an accent with Cmd or Control down

		switch (e.getKeyCode()) {
			case KeyEvent.VK_ALT:
			case KeyEvent.VK_SHIFT:
			case KeyEvent.VK_META:
			case KeyEvent.VK_CONTROL:
				return false;
		}

		return acceptsKeyEvents(e.getComponent());
	}

	/** True for a component that shortcuts should work in: not one that takes text input. */
	static boolean acceptsKeyEvents(Component c) {
		if (c == null || c instanceof JTextComponent)
			return false;

		return c.getInputMethodRequests() == null;
	}

	private static void replayPress(KeyEvent release) {
		var press = new KeyEvent(
				release.getComponent(),
				KeyEvent.KEY_PRESSED,
				release.getWhen(),
				release.getModifiersEx(),
				release.getKeyCode(),
				KeyEvent.CHAR_UNDEFINED,
				release.getKeyLocation()
		);
		// Doesn't go through the KeyEventDispatchers again
		KeyboardFocusManager.getCurrentKeyboardFocusManager().redispatchEvent(release.getComponent(), press);
	}
}
