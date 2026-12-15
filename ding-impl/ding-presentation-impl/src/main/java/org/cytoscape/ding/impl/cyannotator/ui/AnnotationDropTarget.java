package org.cytoscape.ding.impl.cyannotator.ui;

import java.awt.datatransfer.DataFlavor;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDragEvent;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.dnd.DropTargetEvent;
import java.io.File;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.UIManager;

import org.cytoscape.application.CyUserLog;
import org.cytoscape.ding.impl.DRenderingEngine;
import org.cytoscape.ding.impl.cyannotator.tasks.DropAnnotationsTask;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.work.TaskIterator;
import org.cytoscape.work.swing.DialogTaskManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
 * Lets the user create annotations by dropping image files, text files or a piece of text onto the network view.
 */
public class AnnotationDropTarget extends DropTargetAdapter {

	private static final Logger logger = LoggerFactory.getLogger(CyUserLog.NAME);
	
	private final JComponent component;
	private final DRenderingEngine re;
	private final CyServiceRegistrar serviceRegistrar;

	public AnnotationDropTarget(JComponent component, DRenderingEngine re, CyServiceRegistrar serviceRegistrar) {
		this.component = component;
		this.re = re;
		this.serviceRegistrar = serviceRegistrar;
		
		new DropTarget(component, DnDConstants.ACTION_COPY, this);
	}
	
	@Override
	public void dragEnter(DropTargetDragEvent evt) {
		if (isAcceptable(evt)) {
			evt.acceptDrag(DnDConstants.ACTION_COPY);
			component.setBorder(BorderFactory.createLineBorder(UIManager.getColor("Focus.color"), 2));
		} else {
			evt.rejectDrag();
		}
	}
	
	@Override
	public void dragOver(DropTargetDragEvent evt) {
		if (isAcceptable(evt))
			evt.acceptDrag(DnDConstants.ACTION_COPY);
		else
			evt.rejectDrag();
	}
	
	@Override
	public void dragExit(DropTargetEvent evt) {
		component.setBorder(null);
	}

	@Override
	@SuppressWarnings("unchecked")
	public void drop(DropTargetDropEvent evt) {
		component.setBorder(null);
		
		boolean hasFiles = evt.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
		
		if (!hasFiles && !evt.isDataFlavorSupported(DataFlavor.stringFlavor)) {
			evt.rejectDrop();
			return;
		}
		
		evt.acceptDrop(DnDConstants.ACTION_COPY);
		DropAnnotationsTask task = null;
		
		try {
			var t = evt.getTransferable();
			
			if (hasFiles)
				task = new DropAnnotationsTask(
						(List<File>) t.getTransferData(DataFlavor.javaFileListFlavor), re, evt.getLocation(), serviceRegistrar);
			else
				task = new DropAnnotationsTask(
						(String) t.getTransferData(DataFlavor.stringFlavor), re, evt.getLocation(), serviceRegistrar);
		} catch (Exception e) {
			logger.error("Cannot create annotations by Drag-and-Drop.", e);
		}
		
		evt.dropComplete(task != null);
		
		if (task != null)
			serviceRegistrar.getService(DialogTaskManager.class).execute(new TaskIterator(task));
	}
	
	private static boolean isAcceptable(DropTargetDragEvent evt) {
		return evt.isDataFlavorSupported(DataFlavor.javaFileListFlavor)
				|| evt.isDataFlavorSupported(DataFlavor.stringFlavor);
	}
}
