package org.cytoscape.graph.render.immed.arrow;

/*
 * #%L
 * Cytoscape Ding View/Presentation Impl (ding-presentation-impl)
 * $Id:$
 * $HeadURL:$
 * %%
 * Copyright (C) 2009 - 2026 The Cytoscape Consortium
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

import java.awt.BasicStroke;
import java.awt.geom.GeneralPath;

/**
 * The Molecular Interaction Map (MIM) line endings that pathway diagrams use,
 * with the geometry PathVisio and WikiPathways use for them.
 * 
 * Arrow coordinates put the end of the edge (where it meets the node) at
 * x = 0, with the edge coming from negative x; the edge line stops at
 * x = -tOffset, where each glyph starts. PathVisio's shapes are in pixels
 * at line width 1, so they're scaled by 1/6 to suit Cytoscape's arrow
 * sizes. The glyphs are lines, drawn as thin filled outlines.
 */
public class MimArrow extends AbstractArrow {

	public enum Type { CLEAVAGE, BRANCHING_LEFT, BRANCHING_RIGHT, TRANSCRIPTION_TRANSLATION }

	/** Pixels in PathVisio's shapes to Cytoscape arrow units. */
	private static final double SCALE = 1.0 / 6.0;
	/** Width of the glyph's line, in arrow units. */
	private static final float LINE_WIDTH = 0.2f;

	// PathVisio's constants (MIMShapes)
	private static final double CLEAVAGE_FIRST = 10;
	private static final double BRANCH_LOCATION = 8;
	private static final double ARROWHEIGHT = 4;
	private static final double ARROWWIDTH = 9;
	private static final double TAIL = Math.floor(ARROWWIDTH / 2);

	public MimArrow(Type type) {
		super(tOffset(type));
		arrow = new BasicStroke(LINE_WIDTH, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND)
				.createStrokedShape(path(type));
	}

	private static double tOffset(Type type) {
		switch (type) {
			case CLEAVAGE:
				return CLEAVAGE_FIRST * SCALE;
			case BRANCHING_LEFT:
			case BRANCHING_RIGHT:
				return BRANCH_LOCATION * SCALE;
			case TRANSCRIPTION_TRANSLATION:
			default:
				return (TAIL + ARROWWIDTH + ARROWHEIGHT) * SCALE;
		}
	}

	private static GeneralPath path(Type type) {
		final GeneralPath p = new GeneralPath();

		switch (type) {
			case CLEAVAGE: {
				// A step out to one side, then a diagonal back across the edge
				// to the node: a zigzag. PathVisio's diagonal overshoots the
				// node by the length of the step; this one ends at the node.
				final double l = CLEAVAGE_FIRST * SCALE;
				p.moveTo(-l, 0);
				p.lineTo(-l, -l);
				p.lineTo(0, l);
				break;
			}
			case BRANCHING_LEFT: {
				final double l = BRANCH_LOCATION * SCALE;
				p.moveTo(-l, 0);
				p.lineTo(0, l);
				break;
			}
			case BRANCHING_RIGHT: {
				final double l = BRANCH_LOCATION * SCALE;
				p.moveTo(-l, 0);
				p.lineTo(0, -l);
				break;
			}
			case TRANSCRIPTION_TRANSLATION:
			default: {
				// PathVisio puts the shape's origin where the line ends, which
				// is gap = ARROWWIDTH + ARROWHEIGHT before the node.
				final double gap = ARROWWIDTH + ARROWHEIGHT;
				// a bent line out to one side...
				moveTo(p, -TAIL, 0, gap);
				lineTo(p, -TAIL, ARROWHEIGHT * 2, gap);
				lineTo(p, TAIL, ARROWHEIGHT * 2, gap);
				// ...ending in an open arrowhead
				lineTo(p, TAIL, ARROWHEIGHT * 3, gap);
				lineTo(p, TAIL + ARROWWIDTH, ARROWHEIGHT * 2, gap);
				lineTo(p, TAIL, ARROWHEIGHT, gap);
				p.closePath();
				break;
			}
		}

		return p;
	}

	private static void moveTo(GeneralPath p, double x, double y, double gap) {
		p.moveTo((x - gap) * SCALE, y * SCALE);
	}

	private static void lineTo(GeneralPath p, double x, double y, double gap) {
		p.lineTo((x - gap) * SCALE, y * SCALE);
	}
}
