package org.cytoscape.ding.impl.cyannotator.tasks;

import java.awt.geom.Point2D;
import java.util.UUID;

import org.cytoscape.ding.impl.cyannotator.annotations.GraphicsUtilities;
import org.cytoscape.ding.internal.util.ColorUtil;
import org.cytoscape.model.CyIdentifiable;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNode;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.model.View;
import org.cytoscape.view.presentation.annotations.Annotation;
import org.cytoscape.view.presentation.annotations.AnnotationManager;
import org.cytoscape.view.presentation.annotations.ArrowAnnotation;
import org.cytoscape.view.presentation.annotations.ArrowAnnotation.ArrowEnd;
import org.cytoscape.work.TaskMonitor;
import org.cytoscape.work.Tunable;

/**
 * Command options for arrow annotations. Each end of an arrow can be an
 * annotation, a point, or (for the target) a node. An arrow from a point to
 * a point is a free line; with no arrowheads it is a plain line.
 */
public class ArrowAnnotationTunables extends AbstractAnnotationTunables {

	// The standard options aren't used for arrows, because they need an x and y
	@Tunable(context = "nogui",
			description = "The new name for this annotation, which will appear to users in the Annotations Panel")
	public String newName = null;

	@Tunable(context = "nogui", description = "The canvas layer this annotation should be on: foreground or background")
	public String canvas = null;

	@Tunable(context = "nogui",
			description = "The UUID or name of the annotation the arrow starts at. "
					+ "Give either this or sourceX and sourceY.")
	public String sourceAnnotation = null;

	@Tunable(context = "nogui",
			description = "The X location the arrow starts at, in network view units. "
					+ "Use with sourceY, instead of sourceAnnotation.")
	public Double sourceX = null;

	@Tunable(context = "nogui",
			description = "The Y location the arrow starts at, in network view units. "
					+ "Use with sourceX, instead of sourceAnnotation.")
	public Double sourceY = null;

	@Tunable(context = "nogui",
			description = "The UUID or name of the annotation the arrow ends at. "
					+ "Give this, targetNode, or targetX and targetY.")
	public String targetAnnotation = null;

	@Tunable(context = "nogui",
			description = "The node the arrow ends at, by name or SUID. "
					+ "Give this, targetAnnotation, or targetX and targetY.")
	public String targetNode = null;

	@Tunable(context = "nogui",
			description = "The X location the arrow ends at, in network view units. "
					+ "Use with targetY, instead of targetAnnotation or targetNode.")
	public Double targetX = null;

	@Tunable(context = "nogui",
			description = "The Y location the arrow ends at, in network view units. "
					+ "Use with targetX, instead of targetAnnotation or targetNode.")
	public Double targetY = null;

	@Tunable(context = "nogui", description = "The color of the line as an RGB hex string")
	public String lineColor = null;

	@Tunable(context = "nogui", description = "The width of the line")
	public Double lineWidth = null;

	@Tunable(context = "nogui",
			description = "The arrowhead at the source end: Circle, Closed Arrow, Concave Arrow, Diamond, "
					+ "Open Arrow, No Arrow, X Arrow, Triangular Head or T-Shape")
	public String sourceArrow = null;

	@Tunable(context = "nogui", description = "The size of the arrowhead at the source end")
	public Double sourceArrowSize = null;

	@Tunable(context = "nogui",
			description = "The color of the arrowhead at the source end as an RGB hex string (the line color if not given)")
	public String sourceArrowColor = null;

	@Tunable(context = "nogui",
			description = "The arrowhead at the target end: Circle, Closed Arrow, Concave Arrow, Diamond, "
					+ "Open Arrow, No Arrow, X Arrow, Triangular Head or T-Shape")
	public String targetArrow = null;

	@Tunable(context = "nogui", description = "The size of the arrowhead at the target end")
	public Double targetArrowSize = null;

	@Tunable(context = "nogui",
			description = "The color of the arrowhead at the target end as an RGB hex string (the line color if not given)")
	public String targetArrowColor = null;

	public boolean hasSource() {
		return sourceAnnotation != null || (sourceX != null && sourceY != null);
	}

	public boolean hasTarget() {
		return targetAnnotation != null || targetNode != null || (targetX != null && targetY != null);
	}

	/**
	 * Sets the arrow's ends and style from the options that were given.
	 *
	 * @throws IllegalArgumentException if an end names an annotation or node that
	 * isn't in the view, or an arrowhead type isn't known
	 */
	public void update(TaskMonitor tm, ArrowAnnotation arrow, CyNetworkView view, AnnotationManager annotationManager) {
		if (newName != null)
			arrow.setName(newName);
		
		if (canvas != null) {
			if (!canvas.equalsIgnoreCase(Annotation.FOREGROUND) && !canvas.equalsIgnoreCase(Annotation.BACKGROUND))
				throw new IllegalArgumentException("canvas must be foreground or background");
			
			arrow.setCanvas(canvas.toLowerCase());
		}

		// Source
		if (sourceAnnotation != null) {
			var source = findAnnotation(sourceAnnotation, view, annotationManager);

			if (source == null)
				throw new IllegalArgumentException("Can't find an annotation with UUID or name '" + sourceAnnotation + "'");
			if (source == arrow || source instanceof ArrowAnnotation)
				throw new IllegalArgumentException("An arrow can't start at an arrow annotation");

			arrow.setSource(source);
		} else if (sourceX != null || sourceY != null) {
			arrow.setSourcePoint(point("source", sourceX, sourceY, arrow.getSourcePoint()));
		}

		// Target
		if (targetAnnotation != null) {
			var target = findAnnotation(targetAnnotation, view, annotationManager);

			if (target == null)
				throw new IllegalArgumentException("Can't find an annotation with UUID or name '" + targetAnnotation + "'");
			if (target == arrow)
				throw new IllegalArgumentException("An arrow can't end at itself");

			arrow.setTarget(target);
		} else if (targetNode != null) {
			var nodeView = findNodeView(targetNode, view);

			if (nodeView == null)
				throw new IllegalArgumentException("Can't find a node with name or SUID '" + targetNode + "'");

			arrow.setTarget(nodeView);
		} else if (targetX != null || targetY != null) {
			var current = arrow.getTarget() instanceof Point2D ? (Point2D) arrow.getTarget() : null;
			arrow.setTarget(point("target", targetX, targetY, current));
		}

		// Style
		if (lineColor != null)
			arrow.setLineColor(ColorUtil.parseColor(lineColor));
		if (lineWidth != null)
			arrow.setLineWidth(lineWidth);

		if (sourceArrow != null)
			arrow.setArrowType(ArrowEnd.SOURCE, arrowType(sourceArrow));
		if (sourceArrowSize != null)
			arrow.setArrowSize(ArrowEnd.SOURCE, sourceArrowSize);
		if (sourceArrowColor != null)
			arrow.setArrowColor(ArrowEnd.SOURCE, ColorUtil.parseColor(sourceArrowColor));

		if (targetArrow != null)
			arrow.setArrowType(ArrowEnd.TARGET, arrowType(targetArrow));
		if (targetArrowSize != null)
			arrow.setArrowSize(ArrowEnd.TARGET, targetArrowSize);
		if (targetArrowColor != null)
			arrow.setArrowColor(ArrowEnd.TARGET, ColorUtil.parseColor(targetArrowColor));
	}

	/** A point from the given coordinates; a missing one is kept from the current point. */
	private static Point2D point(String end, Double x, Double y, Point2D current) {
		if ((x == null || y == null) && current == null)
			throw new IllegalArgumentException("Give both " + end + "X and " + end + "Y");

		return new Point2D.Double(
				x != null ? x : current.getX(),
				y != null ? y : current.getY());
	}

	/** Matches an arrowhead by its name ("Open Arrow") or its constant ("OPEN"), ignoring case. */
	static String arrowType(String name) {
		var key = name.trim();

		for (var t : GraphicsUtilities.getSupportedArrowTypeNames()) {
			if (t.equalsIgnoreCase(key))
				return t;
		}

		for (var t : org.cytoscape.ding.impl.cyannotator.annotations.ArrowAnnotationImpl.ArrowType.values()) {
			if (t.name().equalsIgnoreCase(key.replace(' ', '_').replace('-', '_')))
				return t.getName();
		}

		throw new IllegalArgumentException("'" + name + "' is not an arrowhead. Valid ones are: "
				+ GraphicsUtilities.getSupportedArrowTypeNames());
	}

	static Annotation findAnnotation(String uuidOrName, CyNetworkView view, AnnotationManager annotationManager) {
		UUID uuid = null;

		try {
			uuid = UUID.fromString(uuidOrName);
		} catch (IllegalArgumentException e) {
			// a name
		}

		for (var a : annotationManager.getAnnotations(view)) {
			if (uuid != null ? uuid.equals(a.getUUID()) : uuidOrName.equals(a.getName()))
				return a;
		}

		return null;
	}

	static View<CyNode> findNodeView(String nameOrSuid, CyNetworkView view) {
		var network = view.getModel();
		CyNode node = null;

		try {
			node = network.getNode(Long.parseLong(nameOrSuid.trim()));
		} catch (NumberFormatException e) {
			// a name
		}

		if (node == null) {
			var rows = network.getDefaultNodeTable().getMatchingRows(CyNetwork.NAME, nameOrSuid);

			for (var row : rows) {
				node = network.getNode(row.get(CyIdentifiable.SUID, Long.class));

				if (node != null)
					break;
			}
		}

		return node == null ? null : view.getNodeView(node);
	}
}
