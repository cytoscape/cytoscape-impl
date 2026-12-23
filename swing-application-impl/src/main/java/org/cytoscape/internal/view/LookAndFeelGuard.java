package org.cytoscape.internal.view;

import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.util.function.Function;

import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
 * Keeps Cytoscape's Swing look and feel in place when an app replaces it (CYTOSCAPE-13085).
 * <p>
 * The look and feel is global to the whole JVM, so an app that calls
 * {@link UIManager#setLookAndFeel} changes every dialog and menu Cytoscape opens afterwards.
 * Some older apps do this (GIANT switches to Metal), and on Linux Cytoscape's Nimbus components
 * then fail to paint, which also stops the menus from opening. This puts Cytoscape's look and
 * feel back and logs which class changed it. A change made on the event dispatch thread is
 * undone before {@link UIManager#setLookAndFeel} returns, so nothing is painted with the wrong
 * look and feel; a change made on another thread is undone on the event dispatch thread.
 * <p>
 * Settings Cytoscape made with {@link UIManager#put} survive a look and feel change, so
 * setting the original look and feel again is enough to restore them. Windows the app built
 * while its look and feel was active keep it.
 */
public class LookAndFeelGuard implements PropertyChangeListener {

	private static final Logger logger = LoggerFactory.getLogger(LookAndFeelGuard.class);

	private final LookAndFeel cytoscapeLookAndFeel;
	private final Function<Class<?>, String> sourceNamer;
	private boolean restorePending;
	private String changedBy;

	/**
	 * @param sourceNamer describes the class that changed the look and feel in the log, for
	 *                    example by adding the name of the bundle it came from
	 */
	public LookAndFeelGuard(LookAndFeel cytoscapeLookAndFeel, Function<Class<?>, String> sourceNamer) {
		this.cytoscapeLookAndFeel = cytoscapeLookAndFeel;
		this.sourceNamer = sourceNamer;
	}

	public void install() {
		UIManager.addPropertyChangeListener(this);
	}

	public void uninstall() {
		UIManager.removePropertyChangeListener(this);
	}

	@Override
	public void propertyChange(PropertyChangeEvent evt) {
		if (!"lookAndFeel".equals(evt.getPropertyName()) || isCytoscapeLookAndFeel(evt.getNewValue()))
			return;

		// The event is fired on the caller's thread, so the caller is on the stack now
		synchronized (this) {
			if (changedBy == null)
				changedBy = findCaller();

			if (restorePending)
				return;

			restorePending = true;
		}

		if (SwingUtilities.isEventDispatchThread())
			restore();
		else
			SwingUtilities.invokeLater(this::restore);
	}

	void restore() {
		String source;

		synchronized (this) {
			source = changedBy;
			changedBy = null;
			restorePending = false;
		}

		var current = UIManager.getLookAndFeel();

		if (isCytoscapeLookAndFeel(current))
			return;

		logger.warn("{} changed the Swing look and feel to {}. Setting Cytoscape's look and feel ({}) again.",
				source != null ? source : "Unknown code",
				current != null ? current.getName() : "none",
				cytoscapeLookAndFeel.getName());

		try {
			UIManager.setLookAndFeel(cytoscapeLookAndFeel);
		} catch (Exception e) {
			logger.error("Could not set Cytoscape's look and feel again", e);
		}
	}

	private boolean isCytoscapeLookAndFeel(Object laf) {
		return laf != null && laf.getClass() == cytoscapeLookAndFeel.getClass();
	}

	private String findCaller() {
		try {
			var caller = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE)
					.walk(frames -> frames
							.map(StackWalker.StackFrame::getDeclaringClass)
							.filter(c -> c != LookAndFeelGuard.class && !isPlatformClass(c.getName()))
							.findFirst()
							.orElse(null));

			return caller != null ? sourceNamer.apply(caller) : null;
		} catch (Exception e) {
			return null;
		}
	}

	private static boolean isPlatformClass(String name) {
		return name.startsWith("java.") || name.startsWith("javax.") || name.startsWith("sun.")
				|| name.startsWith("jdk.") || name.startsWith("com.sun.");
	}
}
