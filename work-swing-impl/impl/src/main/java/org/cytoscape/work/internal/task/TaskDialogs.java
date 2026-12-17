package org.cytoscape.work.internal.task;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

import javax.swing.SwingUtilities;

/**
 * Hides the progress dialogs of all the running tasks while a tunables dialog is open.
 * <p>
 * Both are modal, and an open progress dialog blocks the input to a tunables dialog, no matter which one was 
 * opened first. If the running task is waiting for that tunables dialog, because the task has executed
 * another task, then neither of them could ever be closed (CYTOSCAPE-11503).
 * </p>
 * All methods must be called on the EDT.
 */
class TaskDialogs {

	private final Set<SwingTaskMonitor> monitors = new LinkedHashSet<>();
	private int openTunables;
	
	void add(SwingTaskMonitor monitor) {
		monitors.add(monitor);
	}
	
	void remove(SwingTaskMonitor monitor) {
		monitors.remove(monitor);
	}
	
	boolean isSuspended() {
		return openTunables > 0;
	}
	
	/**
	 * Runs code that may open a tunables dialog and wait for it to be closed.
	 */
	void runSuspended(Runnable showTunables) {
		openTunables++;
		// Copy the set, because hiding a dialog can run other code that closes one
		new ArrayList<>(monitors).forEach(SwingTaskMonitor::updateVisibility);
		
		try {
			showTunables.run();
		} finally {
			openTunables--;
			
			// Showing a modal dialog blocks until it is closed, and the task may be waiting for us to return
			if (!isSuspended())
				monitors.forEach(m -> SwingUtilities.invokeLater(m::updateVisibility));
		}
	}
}
