package org.cytoscape.cg.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;

import org.junit.Test;

public class SVGLayerTest {

	private static final String SVG = """
			<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink"
				width="100" height="100" viewBox="0 0 100 100">
				<defs>
					<clipPath id="clip"><rect x="0" y="0" width="50" height="50"/></clipPath>
					<path id="glyph" d="M 0 0 L 20 0 L 20 20 L 0 20 z"/>
				</defs>
				<path d="M 10 10 L 90 10 L 90 40 L 10 40 z" clip-path="url(#clip)"/>
				<use xlink:href="#glyph" x="60" y="60"/>
			</svg>
			""";

	@Test
	public void testClipPathOnlyAffectsItsOwnElement() {
		// CYTOSCAPE-13153: whatever was drawn after an element that has a "clip-path" used to be clipped as well
		var img = new SVGLayer(SVG).createImage(new Rectangle(100, 100));

		assertNotEquals("Inside the clip path", 0, alpha(img, 30, 25));
		assertEquals("Outside the clip path", 0, alpha(img, 70, 25));
		assertNotEquals("Element drawn after the clipped one", 0, alpha(img, 70, 70));
	}

	private static int alpha(BufferedImage img, int x, int y) {
		return img.getRGB(x, y) >>> 24;
	}
}
