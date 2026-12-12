package org.cytoscape.internal.view.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Locale;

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

/**
 * CYTOSCAPE-12890: the export size shown in a network view's tool bar.
 */
public class ExportSizeTest {

	@Test
	public void testSizeAt72PixelsPerInch() {
		var size = ExportSize.of(720, 360, 1.0);

		assertEquals(10.0, size.widthInches(), 1e-9);
		assertEquals(5.0, size.heightInches(), 1e-9);
		assertEquals(25.4, size.widthCm(), 1e-9);
		assertEquals(12.7, size.heightCm(), 1e-9);
		assertEquals(1.0, size.pointsPerUnit(), 1e-9);
	}

	@Test
	public void testZoomOnlyChangesHowBigThingsPrint() {
		var size = ExportSize.of(720, 360, 0.5);

		assertEquals(10.0, size.widthInches(), 1e-9);
		assertEquals(0.5, size.pointsPerUnit(), 1e-9);
	}

	@Test
	public void testLabels() {
		var size = ExportSize.of(518.4, 367.2, 1.0);  // 7.2 x 5.1 in

		assertEquals("7.2 × 5.1 in", size.getLabel(true));
		assertEquals("18.3 × 13.0 cm", size.getLabel(false));
	}

	@Test
	public void testToolTip() {
		var tip = ExportSize.of(720, 360, 0.75).getToolTip();

		assertTrue(tip, tip.contains("10.00 × 5.00 in"));
		assertTrue(tip, tip.contains("25.4 × 12.7 cm"));
		assertTrue(tip, tip.contains("<b>0.75 pt</b>"));
		assertTrue(tip, tip.contains("prints at 9 pt"));
	}

	@Test
	public void testUnitsByCountry() {
		assertTrue(ExportSize.usesInches(Locale.US));
		assertFalse(ExportSize.usesInches(Locale.UK));
		assertFalse(ExportSize.usesInches(Locale.GERMANY));
		assertFalse(ExportSize.usesInches(Locale.ENGLISH));  // no country
		assertFalse(ExportSize.usesInches(null));
	}
}
