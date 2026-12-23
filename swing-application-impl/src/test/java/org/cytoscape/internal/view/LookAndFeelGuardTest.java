package org.cytoscape.internal.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.plaf.metal.MetalLookAndFeel;
import javax.swing.plaf.nimbus.NimbusLookAndFeel;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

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

public class LookAndFeelGuardTest {

	private LookAndFeel original;
	private LookAndFeelGuard guard;
	private String namedSource;

	@Before
	public void setUp() throws Exception {
		original = UIManager.getLookAndFeel();
		UIManager.setLookAndFeel(new NimbusLookAndFeel());
		guard = new LookAndFeelGuard(UIManager.getLookAndFeel(), c -> namedSource = c.getName());
		guard.install();
	}

	@After
	public void tearDown() throws Exception {
		guard.uninstall();
		UIManager.setLookAndFeel(original);
	}

	@Test
	public void putsBackCytoscapeLookAndFeelAfterAnAppChangesIt() throws Exception {
		UIManager.setLookAndFeel(new MetalLookAndFeel());
		flushEventQueue();

		assertTrue(UIManager.getLookAndFeel() instanceof NimbusLookAndFeel);
		assertEquals(LookAndFeelGuardTest.class.getName(), namedSource);
	}

	@Test
	public void keepsSettingsMadeWithPut() throws Exception {
		UIManager.put("Table.selectionBackground", java.awt.Color.ORANGE);
		UIManager.setLookAndFeel(new MetalLookAndFeel());
		flushEventQueue();

		assertEquals(java.awt.Color.ORANGE, UIManager.getColor("Table.selectionBackground"));
		UIManager.put("Table.selectionBackground", null);
	}

	@Test
	public void putsItBackBeforeTheCallReturnsOnTheEventThread() throws Exception {
		var lafAfterCall = new LookAndFeel[1];
		SwingUtilities.invokeAndWait(() -> {
			try {
				UIManager.setLookAndFeel(new MetalLookAndFeel());
				lafAfterCall[0] = UIManager.getLookAndFeel();
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		});

		assertTrue(lafAfterCall[0] instanceof NimbusLookAndFeel);
		assertTrue(namedSource.startsWith(LookAndFeelGuardTest.class.getName()));
	}

	@Test
	public void doesNothingOnceUninstalled() throws Exception {
		guard.uninstall();
		UIManager.setLookAndFeel(new MetalLookAndFeel());
		flushEventQueue();

		assertTrue(UIManager.getLookAndFeel() instanceof MetalLookAndFeel);
		assertNull(namedSource);
	}

	private static void flushEventQueue() throws Exception {
		SwingUtilities.invokeAndWait(() -> {});
	}
}
