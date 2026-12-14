package org.cytoscape.ding.impl.canvas;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.Random;
import java.util.concurrent.Executors;

import org.junit.Test;

public class LayerCompositorTest {

	@Test
	public void testBandCount() {
		assertEquals(1, LayerCompositor.bandCount(8, 100_000, 100));
		assertEquals(4, LayerCompositor.bandCount(8, 1_000_000, 1000));
		assertEquals(8, LayerCompositor.bandCount(8, 7_600_000, 2000));
		assertEquals(3, LayerCompositor.bandCount(8, 7_600_000, 3));
		assertEquals(1, LayerCompositor.bandCount(1, 7_600_000, 2000));
	}

	@Test
	public void testBandsMatchOneThread() {
		int w = 1000, h = 1200;
		var a = randomLayer(w, h, 1);
		var b = randomLayer(w, h, 2);

		var single = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
		var g = single.createGraphics();
		g.setColor(Color.WHITE);
		g.fillRect(0, 0, w, h);
		g.drawImage(a, 0, 0, null);
		g.drawImage(b, 7, -5, null);
		g.dispose();

		var banded = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
		var executor = Executors.newFixedThreadPool(4);
		try {
			new LayerCompositor().add(a).add(null).add(b, 7, -5).composite(banded, Color.WHITE, executor);
		} finally {
			executor.shutdown();
		}
		assertArrayEquals(single.getRGB(0, 0, w, h, null, 0, w), banded.getRGB(0, 0, w, h, null, 0, w));
	}

	/** A transparent fill replaces the previous frame instead of drawing nothing over it. */
	@Test
	public void testTransparentFillClearsReusedImage() {
		int w = 300, h = 400;
		var dest = randomLayer(w, h, 3); // the previous frame
		var executor = Executors.newFixedThreadPool(4);
		try {
			new LayerCompositor().add(new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE))
					.composite(dest, new Color(0, 0, 0, 0), executor);
		} finally {
			executor.shutdown();
		}
		for(int argb : dest.getRGB(0, 0, w, h, null, 0, w))
			assertEquals(0, argb >>> 24);
	}

	private static BufferedImage randomLayer(int w, int h, long seed) {
		var rnd = new Random(seed);
		var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
		var g = image.createGraphics();
		for(int i = 0; i < 500; i++) {
			g.setColor(new Color(rnd.nextInt(256), rnd.nextInt(256), rnd.nextInt(256), rnd.nextInt(256)));
			g.fillOval(rnd.nextInt(w), rnd.nextInt(h), 20 + rnd.nextInt(200), 20 + rnd.nextInt(200));
		}
		g.dispose();
		return image;
	}
}
