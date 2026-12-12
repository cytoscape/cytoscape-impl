package org.cytoscape.internal.view.util;

import java.util.Locale;
import java.util.Set;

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
 * How big a network view comes out when exported as PDF (with page size "Auto") or SVG: those print the
 * visible area at 72 screen pixels to the inch, so a size of 1 at the current zoom prints at "zoom" points.
 * Shown in the view's tool bar to help size networks for figures (CYTOSCAPE-12890).
 *
 * @param widthInches the width of the visible area, printed
 * @param heightInches the height of the visible area, printed
 * @param pointsPerUnit what a size of 1 (a node's width, a font size, a line width) prints as, in points
 */
public record ExportSize(double widthInches, double heightInches, double pointsPerUnit) {

	public static final double PIXELS_PER_INCH = 72.0;
	public static final double CM_PER_INCH = 2.54;

	/** Countries that measure in inches. */
	private static final Set<String> INCH_COUNTRIES = Set.of("US", "LR", "MM");

	/**
	 * @param widthPixels the view's width, in screen pixels
	 * @param heightPixels the view's height, in screen pixels
	 * @param zoom the view's scale factor (1 is 100%)
	 */
	public static ExportSize of(double widthPixels, double heightPixels, double zoom) {
		return new ExportSize(widthPixels / PIXELS_PER_INCH, heightPixels / PIXELS_PER_INCH, zoom);
	}

	public double widthCm() {
		return widthInches * CM_PER_INCH;
	}

	public double heightCm() {
		return heightInches * CM_PER_INCH;
	}

	/** Whether to show inches rather than centimetres where people use this locale. */
	public static boolean usesInches(Locale locale) {
		return locale != null && INCH_COUNTRIES.contains(locale.getCountry());
	}

	/** The size for the tool bar, such as "7.2 × 5.1 in" or "18.3 × 13.0 cm". */
	public String getLabel(boolean inches) {
		return inches
				? String.format(Locale.ROOT, "%.1f × %.1f in", widthInches, heightInches)
				: String.format(Locale.ROOT, "%.1f × %.1f cm", widthCm(), heightCm());
	}

	/** What the numbers mean, for the tool tip. */
	public String getToolTip() {
		return String.format(Locale.ROOT,
				"<html>Exported as PDF (page size Auto) or SVG, this view is "
				+ "<b>%.2f × %.2f in</b> (%.1f × %.1f cm).<br>"
				+ "At the current zoom, a size of 1 prints as <b>%s pt</b>, so a 12 pt label prints at %s pt.<br>"
				+ "Resize the window to change the page, and zoom to change how big the network is on it.</html>",
				widthInches, heightInches, widthCm(), heightCm(), format(pointsPerUnit), format(12 * pointsPerUnit));
	}

	private static String format(double value) {
		var text = String.format(Locale.ROOT, "%.2f", value);
		return text.contains(".") ? text.replaceAll("0+$", "").replaceAll("\\.$", "") : text;
	}
}
