package org.cytoscape.ding.impl.cyannotator.tasks;

import static org.cytoscape.ding.internal.util.ViewUtil.invokeOnEDTAndWait;

import java.awt.Point;
import java.io.File;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import javax.imageio.ImageIO;

import org.cytoscape.cg.model.AbstractURLImageCustomGraphics;
import org.cytoscape.cg.model.BitmapCustomGraphics;
import org.cytoscape.cg.model.CustomGraphicsManager;
import org.cytoscape.cg.model.SVGCustomGraphics;
import org.cytoscape.ding.impl.DRenderingEngine;
import org.cytoscape.ding.impl.cyannotator.annotations.DingAnnotation;
import org.cytoscape.ding.impl.cyannotator.annotations.ImageAnnotationImpl;
import org.cytoscape.ding.impl.cyannotator.annotations.TextAnnotationImpl;
import org.cytoscape.ding.impl.cyannotator.create.AbstractDingAnnotationFactory;
import org.cytoscape.ding.impl.cyannotator.utils.ViewUtils;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.view.presentation.annotations.Annotation;
import org.cytoscape.view.presentation.annotations.AnnotationFactory;
import org.cytoscape.work.AbstractTask;
import org.cytoscape.work.TaskMonitor;

/*
 * #%L
 * Cytoscape Ding View/Presentation Impl (ding-presentation-impl)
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
 * Creates one annotation for each image or text file (or for the piece of text) the user dropped onto the network view.
 */
public class DropAnnotationsTask extends AbstractTask {

	/** A text annotation is just a label, so this is already too much text. */
	static final int MAX_TEXT_LENGTH = 5_000;
	
	private static final Set<String> IMAGE_EXTENSIONS = Set.of("png", "jpg", "jpeg", "gif", "svg");
	private static final Set<String> TEXT_EXTENSIONS = Set.of("txt", "text");
	/** Distance in pixels between annotations that are created by the same drop, so they don't hide each other. */
	private static final int OFFSET = 20;
	
	private final List<File> files;
	private final String text;
	private final DRenderingEngine re;
	private final Point location;
	private final CyServiceRegistrar serviceRegistrar;

	public DropAnnotationsTask(List<File> files, DRenderingEngine re, Point location, CyServiceRegistrar serviceRegistrar) {
		this(List.copyOf(files), null, re, location, serviceRegistrar);
	}
	
	public DropAnnotationsTask(String text, DRenderingEngine re, Point location, CyServiceRegistrar serviceRegistrar) {
		this(List.of(), text, re, location, serviceRegistrar);
	}
	
	private DropAnnotationsTask(
			List<File> files,
			String text,
			DRenderingEngine re,
			Point location,
			CyServiceRegistrar serviceRegistrar
	) {
		this.files = files;
		this.text = text;
		this.re = re;
		this.location = location;
		this.serviceRegistrar = serviceRegistrar;
	}

	@Override
	public void run(TaskMonitor tm) throws Exception {
		tm.setTitle("Add Annotations");
		
		// Each content is either a String or an image. Load everything first, because files can be slow to read.
		var contents = new ArrayList<Object>();
		var errors = new ArrayList<String>();
		
		if (text != null)
			addContent("The text", () -> checkText(text), contents, errors);
		
		for (var file : files) {
			if (cancelled)
				return;
			
			addContent(file.getName(), () -> load(file), contents, errors);
		}
		
		if (!contents.isEmpty())
			invokeOnEDTAndWait(() -> createAnnotations(contents));
		
		if (!errors.isEmpty()) {
			var msg = String.join("\n", errors);
			
			if (contents.isEmpty())
				throw new IllegalArgumentException(msg);
			
			tm.showMessage(TaskMonitor.Level.WARN, msg);
		}
	}

	private interface Loader {
		Object load() throws Exception;
	}
	
	private static void addContent(String name, Loader loader, List<Object> contents, List<String> errors) {
		try {
			contents.add(loader.load());
		} catch (Exception e) {
			errors.add(name + " cannot be added as an annotation: " + e.getMessage());
		}
	}
	
	private Object load(File file) throws IOException {
		var name = file.getName();
		var ext = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
		
		if (file.isFile() && IMAGE_EXTENSIONS.contains(ext))
			return loadImage(file, ext.equals("svg"));
		if (file.isFile() && TEXT_EXTENSIONS.contains(ext))
			return loadText(file);
		
		throw new IOException("only image (PNG, JPEG, GIF, SVG) and text (TXT) files are supported."
				+ " To import a network, drop the file onto the Network panel.");
	}
	
	private AbstractURLImageCustomGraphics<?> loadImage(File file, boolean svg) throws IOException {
		var url = file.toURI().toURL();
		var id = serviceRegistrar.getService(CustomGraphicsManager.class).getNextAvailableID();
		
		if (svg) {
			var code = Files.readString(file.toPath());
			
			try {
				return new SVGCustomGraphics(id, url, code);
			} catch (RuntimeException e) {
				throw new IOException("it is not a valid SVG image.", e);
			}
		}
		
		var img = ImageIO.read(file);
		
		if (img == null)
			throw new IOException("it is not a valid image.");
		
		return new BitmapCustomGraphics(id, url, img);
	}
	
	private static String loadText(File file) throws IOException {
		// No need to load large files (one UTF-8 character has up to 4 bytes)
		if (file.length() > 4L * MAX_TEXT_LENGTH)
			throw tooLong();
		
		try {
			return checkText(Files.readString(file.toPath()));
		} catch (CharacterCodingException e) {
			throw new IOException("it is not a UTF-8 text file.", e);
		}
	}
	
	private static String checkText(String s) throws IOException {
		s = s.replace("\uFEFF", "").replace("\r\n", "\n").replace('\r', '\n').strip();
		
		if (s.isEmpty())
			throw new IOException("there is no text.");
		if (s.length() > MAX_TEXT_LENGTH)
			throw tooLong();
		
		return s;
	}
	
	private static IOException tooLong() {
		return new IOException("the text is too long (the limit is " + MAX_TEXT_LENGTH + " characters).");
	}
	
	private void createAnnotations(List<Object> contents) {
		var cyAnnotator = re.getCyAnnotator();
		
		if (cyAnnotator == null) // The view has been disposed
			return;
		
		cyAnnotator.markUndoEdit(contents.size() == 1 ? "Create Annotation" : "Create Annotations");
		cyAnnotator.clearSelectedAnnotations();
		
		for (int i = 0; i < contents.size(); i++) {
			var annotation = contents.get(i) instanceof String s
					? createTextAnnotation(s)
					: createImageAnnotation((AbstractURLImageCustomGraphics<?>) contents.get(i));
			
			// Center it on the drop location
			var p = re.getTransform().getNodeCoordinates(new Point(location.x + i * OFFSET, location.y + i * OFFSET));
			var bounds = annotation.getBounds();
			annotation.setLocation(p.getX() - bounds.getWidth() / 2.0, p.getY() - bounds.getHeight() / 2.0);
			annotation.update();
			
			cyAnnotator.addAnnotation(annotation);
			ViewUtils.selectAnnotation(re, annotation);
		}
		
		cyAnnotator.postUndoEdit();
	}
	
	private DingAnnotation createTextAnnotation(String s) {
		var annotation = new TextAnnotationImpl(re, Collections.emptyMap());
		applyPreviousStyle(annotation, "TextAnnotation.class");
		annotation.setText(s); // After the style, which also sets the last edited text
		
		return annotation;
	}
	
	private DingAnnotation createImageAnnotation(AbstractURLImageCustomGraphics<?> cg) {
		var annotation = new ImageAnnotationImpl(
				re, cg, 0, 0, 0d, re.getZoom(), serviceRegistrar.getService(CustomGraphicsManager.class));
		applyPreviousStyle(annotation, "ImageAnnotation.class");
		
		return annotation;
	}
	
	/** New annotations have the same style as the last edited one, like the ones added from the Annotation panel. */
	@SuppressWarnings({ "unchecked", "rawtypes" })
	private void applyPreviousStyle(Annotation annotation, String type) {
		var factory = serviceRegistrar.getService(AnnotationFactory.class, "(type=" + type + ")");
		
		if (factory instanceof AbstractDingAnnotationFactory f && f.getEditor() != null)
			f.getEditor().apply(annotation);
	}
}
