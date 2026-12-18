package org.cytoscape.work.internal.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Font;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.SwingUtilities;

import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.util.swing.IconManager;
import org.cytoscape.work.FinishStatus;
import org.cytoscape.work.TaskMonitor.Level;
import org.junit.Test;

/** CYTOSCAPE-12792: errors stay in the status bar until the user looks at them. */
public class TaskStatusBarTest {

	private static TaskStatusBar newStatusBar() {
		var iconManager = (IconManager) Proxy.newProxyInstance(IconManager.class.getClassLoader(),
				new Class<?>[] { IconManager.class },
				(p, m, a) -> m.getReturnType() == Font.class ? new Font(Font.DIALOG, Font.PLAIN, 14) : null);
		var registrar = (CyServiceRegistrar) Proxy.newProxyInstance(CyServiceRegistrar.class.getClassLoader(),
				new Class<?>[] { CyServiceRegistrar.class },
				(p, m, a) -> "getService".equals(m.getName()) && a[0] == IconManager.class ? iconManager : null);
		return new TaskStatusBar(registrar);
	}

	private static void onEDT(Runnable r) throws Exception {
		SwingUtilities.invokeAndWait(r);
	}

	@Test
	public void testErrorStaysUntilHistoryIsOpened() throws Exception {
		onEDT(() -> {
			var bar = newStatusBar();
			var opened = new AtomicInteger();
			bar.addPropertyChangeListener(TaskStatusBar.TASK_HISTORY_CLICK, e -> opened.incrementAndGet());

			bar.setTitle(Level.ERROR, "Could not import the file");
			assertTrue(bar.isShowingError());

			// Later info and success messages don't hide it
			bar.setTitle(Level.INFO, "Layout done");
			bar.setTitle(FinishStatus.Type.SUCCEEDED, "Finished");
			assertEquals("Could not import the file", bar.getTitle());
			assertTrue(bar.isShowingError());

			// A newer error replaces it
			bar.setTitle(FinishStatus.Type.FAILED, "Task failed");
			assertEquals("Task failed", bar.getTitle());

			// Clicking the message opens the Task History and clears it
			var label = bar.getComponent(2);
			for (var l : label.getMouseListeners())
				l.mouseClicked(new java.awt.event.MouseEvent(label, java.awt.event.MouseEvent.MOUSE_CLICKED,
						0, 0, 1, 1, 1, false));
			assertEquals(1, opened.get());
			assertFalse(bar.isShowingError());
			assertEquals("", bar.getTitle());
		});
	}

	@Test
	public void testInfoMessagesAreNotKept() throws Exception {
		onEDT(() -> {
			var bar = newStatusBar();
			bar.setTitle(Level.INFO, "Loading");
			assertFalse(bar.isShowingError());
			bar.setTitle(Level.WARN, "Some rows were skipped");
			assertFalse(bar.isShowingError());
			assertEquals("Some rows were skipped", bar.getTitle());
		});
	}
}
