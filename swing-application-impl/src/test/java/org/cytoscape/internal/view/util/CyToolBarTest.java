package org.cytoscape.internal.view.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;

import org.junit.Test;

public class CyToolBarTest {

	private static final Rectangle SCREEN = new Rectangle(0, 0, 1000, 800);
	private static final Dimension TIP = new Dimension(200, 150);

	@Test
	public void testDefaultToolTipLocationWhenItFitsBelow() {
		assertNull(CyToolBar.getToolTipLocation(new Rectangle(10, 10, 24, 24), TIP, SCREEN));
	}

	@Test
	public void testToolTipIsAboveButtonAtTheBottomOfTheScreen() {
		// CYTOSCAPE-12838: the tool tip used to cover the button
		var p = CyToolBar.getToolTipLocation(new Rectangle(10, 770, 24, 24), TIP, SCREEN);
		assertEquals(new Point(0, -154), p);
	}

	@Test
	public void testToolTipLocationOnSecondScreen() {
		var screen = new Rectangle(1000, -800, 1000, 800);
		var p = CyToolBar.getToolTipLocation(new Rectangle(1010, -30, 24, 24), TIP, screen);
		assertEquals(new Point(0, -154), p);
	}

	@Test
	public void testDefaultToolTipLocationWhenItDoesNotFitAnywhere() {
		assertNull(CyToolBar.getToolTipLocation(new Rectangle(10, 80, 24, 24), TIP, new Rectangle(0, 0, 1000, 200)));
	}
}
