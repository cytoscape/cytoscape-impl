package org.cytoscape.graph.render.immed.nodeshape;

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

import java.awt.Shape;
import java.awt.geom.GeneralPath;

/**
 * A polygon defined by points in a 2x2 box centred on the origin
 * (x and y from -1 to 1, y pointing down), scaled to the node's bounds.
 * The corners can be rounded. The points and the corner radius follow
 * Cytoscape.js, so that styles look the same in both.
 */
public class PolygonNodeShape extends AbstractNodeShape {

	private final double[] points;
	private final boolean rounded;
	private final GeneralPath path = new GeneralPath();
	private final double[] xs;
	private final double[] ys;

	public PolygonNodeShape(byte type, double[] points, boolean rounded) {
		super(type);
		if (points.length < 6 || points.length % 2 != 0)
			throw new IllegalArgumentException("a polygon needs at least 3 x,y points");
		this.points = points.clone();
		this.rounded = rounded;
		this.xs = new double[points.length / 2];
		this.ys = new double[points.length / 2];
	}

	public boolean isRounded() {
		return rounded;
	}

	/** The corner radius Cytoscape.js uses for rounded polygons. */
	public static double cornerRadius(double width, double height) {
		return Math.min(Math.min(width / 10.0, height / 10.0), 8.0);
	}

	@Override
	public Shape getShape(float xMin, float yMin, float xMax, float yMax) {
		final double w = xMax - xMin;
		final double h = yMax - yMin;
		final double cx = (xMin + xMax) / 2.0;
		final double cy = (yMin + yMax) / 2.0;
		final int n = xs.length;

		for (int i = 0; i < n; i++) {
			xs[i] = cx + points[2 * i] * w / 2.0;
			ys[i] = cy + points[2 * i + 1] * h / 2.0;
		}

		path.reset();
		final double radius = rounded ? cornerRadius(w, h) : 0.0;

		if (radius <= 0.0) {
			path.moveTo(xs[0], ys[0]);
			for (int i = 1; i < n; i++)
				path.lineTo(xs[i], ys[i]);
			path.closePath();
			return path;
		}

		for (int i = 0; i < n; i++) {
			final int prev = (i + n - 1) % n;
			final int next = (i + 1) % n;
			final double vx = xs[i], vy = ys[i];
			double ax = xs[prev] - vx, ay = ys[prev] - vy;
			double bx = xs[next] - vx, by = ys[next] - vy;
			final double la = Math.hypot(ax, ay);
			final double lb = Math.hypot(bx, by);
			boolean sharp = la < 1e-9 || lb < 1e-9;

			double t1x = vx, t1y = vy, t2x = vx, t2y = vy;
			double c1x = vx, c1y = vy, c2x = vx, c2y = vy;

			if (!sharp) {
				ax /= la; ay /= la;
				bx /= lb; by /= lb;
				// interior angle at this corner
				final double theta = Math.acos(Math.max(-1.0, Math.min(1.0, ax * bx + ay * by)));
				final double tanHalf = Math.tan(theta / 2.0);

				if (theta < 1e-6 || theta > Math.PI - 1e-6 || tanHalf < 1e-9) {
					sharp = true;
				} else {
					// distance from the corner to where the arc meets each side,
					// kept within half of the shorter side
					final double d = Math.min(radius / tanHalf, Math.min(la, lb) / 2.0);
					final double r = d * tanHalf;
					// Bezier handle length for a circular arc of this sweep
					final double handle = 4.0 / 3.0 * r * Math.tan((Math.PI - theta) / 4.0);

					t1x = vx + ax * d; t1y = vy + ay * d;
					t2x = vx + bx * d; t2y = vy + by * d;
					c1x = t1x - ax * handle; c1y = t1y - ay * handle;
					c2x = t2x - bx * handle; c2y = t2y - by * handle;
				}
			}

			if (i == 0)
				path.moveTo(t1x, t1y);
			else
				path.lineTo(t1x, t1y);

			if (!sharp)
				path.curveTo(c1x, c1y, c2x, c2y, t2x, t2y);
		}

		path.closePath();
		return path;
	}

	/**
	 * The points of a regular polygon with the given number of sides, stretched
	 * to fill the box, as Cytoscape.js's generateUnitNgonPointsFitToSquare does.
	 * Shapes with an odd number of sides point up; even ones have a flat top.
	 */
	public static double[] regularPolygon(int sides) {
		final double increment = 2.0 * Math.PI / sides;
		final double start = sides % 2 == 0 ? Math.PI / 2.0 + increment / 2.0 : Math.PI / 2.0;
		final double[] pts = new double[2 * sides];
		double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
		double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;

		for (int i = 0; i < sides; i++) {
			final double a = start + i * increment;
			pts[2 * i] = Math.cos(a);
			pts[2 * i + 1] = Math.sin(-a);
			minX = Math.min(minX, pts[2 * i]);
			maxX = Math.max(maxX, pts[2 * i]);
			minY = Math.min(minY, pts[2 * i + 1]);
			maxY = Math.max(maxY, pts[2 * i + 1]);
		}

		final double sx = 2.0 / (maxX - minX);
		final double sy = 2.0 / (maxY - minY);
		double newMinY = Double.MAX_VALUE;

		for (int i = 0; i < sides; i++) {
			pts[2 * i] *= sx;
			pts[2 * i + 1] *= sy;
			newMinY = Math.min(newMinY, pts[2 * i + 1]);
		}

		if (newMinY < -1.0) {
			for (int i = 0; i < sides; i++)
				pts[2 * i + 1] += -1.0 - newMinY;
		}

		return pts;
	}

	// Points of Cytoscape Desktop's existing shapes, so that a rounded shape
	// has the same outline as its plain version.

	/** The point at the top centre, the base along the bottom. */
	public static final double[] TRIANGLE_POINTS = { 0, -1,  1, 1,  -1, 1 };

	/** The points at the middle of each side. */
	public static final double[] DIAMOND_POINTS = { 0, -1,  1, 0,  0, 1,  -1, 0 };

	/** Points at the left and right, a flat top and bottom, as HexagonNodeShape draws it. */
	public static final double[] HEXAGON_POINTS;

	/** A flat top, bottom and sides, as OctagonNodeShape draws it. */
	public static final double[] OCTAGON_POINTS;

	/** A rectangle with a point at the right, as in Cytoscape.js. */
	public static final double[] TAG_POINTS = { -1, -1,  0.25, -1,  1, 0,  0.25, 1,  -1, 1 };

	static {
		final double hy = Math.sin(Math.PI / 3.0); // HexagonNodeShape: half-height of a unit hexagon
		HEXAGON_POINTS = new double[] { -1, 0,  -0.5, hy,  0.5, hy,  1, 0,  0.5, -hy,  -0.5, -hy };

		final double o = 2.0 / (2.0 + Math.sqrt(2.0)) - 1.0; // OctagonNodeShape's corner offset
		OCTAGON_POINTS = new double[] { -1, o,  -1, -o,  o, 1,  -o, 1,  1, -o,  1, o,  -o, -1,  o, -1 };
	}
}
