package org.cytoscape.tableimport.internal.task;

import static org.cytoscape.work.TunableValidator.ValidationState.OK;

import java.awt.Dialog;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.lang.reflect.InvocationTargetException;
import java.net.URI;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

import org.cytoscape.application.CyUserLog;
import org.cytoscape.application.swing.CySwingApplication;
import org.cytoscape.io.read.CyTableReader;
import org.cytoscape.io.read.CyTableReaderManager;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.tableimport.internal.reader.AttributeMappingParameters;
import org.cytoscape.tableimport.internal.ui.TablePanelSettings;
import org.cytoscape.work.AbstractTask;
import org.cytoscape.work.ContainsTunables;
import org.cytoscape.work.ProvidesTitle;
import org.cytoscape.work.TaskMonitor;
import org.cytoscape.work.TunableValidator;
import org.slf4j.LoggerFactory;

/*
 * #%L
 * Cytoscape Core Task Impl (core-task-impl)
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

public class CombineTableReaderAndMappingTask extends AbstractTask implements TunableValidator {

	@ProvidesTitle
	public String getTitle() {
		return "Import Columns From Table";
	}

	@ContainsTunables
	public ImportTableDataTask importTableDataTask;
	
	@ContainsTunables
	public CyTableReader tableReader;

	private final URI uri;
	private final TableImportContext tableImportContext;
	private final CyServiceRegistrar serviceRegistrar;

	public CombineTableReaderAndMappingTask(
			final CyTableReader tableReader,
			final TableImportContext tableImportContext,
			final CyServiceRegistrar serviceRegistrar
	) {
		this(tableReader, null, tableImportContext, serviceRegistrar);
	}

	/**
	 * @param uri where the table comes from, so the import can be tried again if it matches nothing; or null
	 */
	public CombineTableReaderAndMappingTask(
			final CyTableReader tableReader,
			final URI uri,
			final TableImportContext tableImportContext,
			final CyServiceRegistrar serviceRegistrar
	) {
		this.tableReader = tableReader;
		this.uri = uri;
		this.tableImportContext = tableImportContext;
		this.serviceRegistrar = serviceRegistrar;
		this.importTableDataTask = new ImportTableDataTask(tableReader, tableImportContext, serviceRegistrar);
	}

	/**
	 * Tries an import again: the dialog for this one starts with the settings used last time.
	 */
	private CombineTableReaderAndMappingTask(
			final CyTableReader tableReader,
			final URI uri,
			final TablePanelSettings panelSettings,
			final ImportTableDataTask.Settings taskSettings,
			final TableImportContext tableImportContext,
			final CyServiceRegistrar serviceRegistrar
	) {
		this(tableReader, uri, tableImportContext, serviceRegistrar);
		importTableDataTask.applySettings(taskSettings);

		var amp = getMappingParameters(tableReader);

		if (amp != null)
			tableImportContext.setPendingSettings(amp, panelSettings);
	}

	@Override
	public ValidationState getValidationState(Appendable errMsg) {
		if (tableReader instanceof TunableValidator) {
			ValidationState readVS = ((TunableValidator) tableReader).getValidationState(errMsg);
			
			if (readVS != OK)
				return readVS;
		}

		if (importTableDataTask instanceof TunableValidator) {
			ValidationState readVS = ((TunableValidator) importTableDataTask).getValidationState(errMsg);
			
			if (readVS != OK)
				return readVS;
		}
		
		return OK;
	}

	@Override
	public void run(TaskMonitor tm) throws Exception {
		// Only offer to try again when the import was set up in the dialog (CYTOSCAPE-12903)
		var amp = getMappingParameters(tableReader);
		var panelSettings = uri != null && tableImportContext != null ? tableImportContext.getUsedSettings(amp) : null;
		importTableDataTask.setRetryOffered(panelSettings != null);

		tableReader.run(tm);
		importTableDataTask.run(tm);

		if (panelSettings != null && importTableDataTask.isNothingImported() && !cancelled && askToTryAgain(amp)) {
			var reader = serviceRegistrar.getService(CyTableReaderManager.class).getReader(uri, uri.toString());

			if (reader != null) {
				insertTasksAfterCurrentTask(new CombineTableReaderAndMappingTask(reader, uri, panelSettings,
						importTableDataTask.getSettings(), tableImportContext, serviceRegistrar));
			}
		}
	}

	private boolean askToTryAgain(AttributeMappingParameters amp) {
		var fileKey = amp != null && amp.getKeyIndex() >= 0 && amp.getAttributeNames() != null
				&& amp.getKeyIndex() < amp.getAttributeNames().length ? amp.getAttributeNames()[amp.getKeyIndex()] : null;
		var networkKey = importTableDataTask.getNetworkKeyColumn();
		var message = "<html><b>No rows were imported.</b><br><br>"
				+ "None of the values in the table's key column" + (fileKey != null ? " (<b>" + escape(fileKey) + "</b>)" : "")
				+ " matched the network's key column" + (networkKey != null ? " (<b>" + escape(networkKey) + "</b>)" : "")
				+ ".<br><br>Change the settings and try again?</html>";
		var tryAgain = new AtomicBoolean();

		try {
			SwingUtilities.invokeAndWait(() -> {
				var options = new Object[] { "Try Again", "Cancel" };
				int choice = JOptionPane.showOptionDialog(getDialogOwner(), message, "Nothing Imported",
						JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
				tryAgain.set(choice == 0);
			});
		} catch (InvocationTargetException e) {
			LoggerFactory.getLogger(CyUserLog.NAME).error("Could not offer to try the import again", e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}

		return tryAgain.get();
	}

	/**
	 * The task's progress dialog is modal, so the question has to belong to it (or whatever modal dialog is
	 * on top), or it would end up behind it.
	 */
	private Window getDialogOwner() {
		var active = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();

		if (active instanceof Dialog && active.isShowing())
			return active;

		Window owner = serviceRegistrar.getService(CySwingApplication.class).getJFrame();

		for (var window : Window.getWindows()) {
			if (window instanceof Dialog dialog && dialog.isModal() && dialog.isShowing())
				owner = window;  // the newest one
		}

		return owner;
	}

	private static String escape(String text) {
		return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	private static AttributeMappingParameters getMappingParameters(CyTableReader reader) {
		return reader instanceof ImportAttributeTableReaderTask task ? task.amp : null;
	}
}
