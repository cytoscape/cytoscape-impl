package org.cytoscape.ding.impl.canvas;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;


/**
 * A NetworkTransform that allows painting onto an image buffer.
 * This allows Canvases to paint in parallel because each canvas can have a separate
 * image buffer.
 */
public class NetworkImageBuffer implements ImageGraphicsProvider {
	
	private static final Color TRANSPARENT_COLOR = new Color(0,0,0,0);
	
	private NetworkTransform transform;
	private BufferedImage image;
	private final int imageType;
	
	/**
	 * Creates a buffer with straight (non-premultiplied) alpha, safe to hand to ImageIO or other code outside the renderer.
	 */
	public NetworkImageBuffer(NetworkTransform transform) {
		this(transform, BufferedImage.TYPE_INT_ARGB);
	}
	
	/**
	 * @param imageType a BufferedImage type with alpha. TYPE_INT_ARGB_PRE is faster for buffers that are only
	 * drawn onto other images, because Java2D composites premultiplied pixels without converting them.
	 */
	public NetworkImageBuffer(NetworkTransform transform, int imageType) {
		this.transform = transform;
		this.imageType = imageType;
		transform.addTransformChangeListener(this::updateImage);
		updateImage();
	}
	
	private synchronized void updateImage() {
		if(image == null) {
			return;
		}
		if(transform.getPixelWidth() != image.getWidth(null) || transform.getPixelHeight() != image.getHeight(null)) {
			this.image = null;
		}
	}
	
	public int getImageType() {
		return imageType;
	}
	
	@Override
	public NetworkTransform getTransform() {
		return transform;
	}
	
	@Override
	public synchronized BufferedImage getImage() {
		if(image == null) {
			image  = new BufferedImage(transform.getPixelWidth(), transform.getPixelHeight(), imageType);
		}
		return image;
	}
	
	
	/*
	 * Returns the Graphics2D object directly from the image buffer, the AffineTransform has not 
	 * been applied yet. To draw in node coordinates make sure to call
	 * g.setTransform(networkImageBuffer.getAffineTransform()).
	 */
	public Graphics2D getGraphics(boolean clear) {
		image = getImage();
		var g = (Graphics2D) image.getGraphics();
		if(clear)
			clear(g);
		return g;
	}
	
	public void clear(Graphics2D g) {
		g.setBackground(TRANSPARENT_COLOR);
		g.clearRect(0, 0, image.getWidth(null), image.getHeight(null));
	}

}
