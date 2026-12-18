package org.cytoscape.command.internal.tunables;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.mock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.cytoscape.command.StringTunableHandler;
import org.cytoscape.command.StringTunableHandlerFactory;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.work.Tunable;
import org.junit.Test;

/**
 * One interceptor is shared by every command. Commands that run at the same time must each get
 * their own arguments: before, a CyBrowser "show" could lose its id and panel and open a second
 * App Store panel in the Results panel (CYTOSCAPE-13205).
 */
public class CommandTunableInterceptorImplTest {

	public static class ShowTask {
		@Tunable public String id;
		@Tunable public String title;
		@Tunable public String panel;
		@Tunable public String text;
	}

	private static CommandTunableInterceptorImpl createInterceptor() {
		var interceptor = new CommandTunableInterceptorImpl(mock(CyServiceRegistrar.class));
		@SuppressWarnings({ "rawtypes", "unchecked" })
		StringTunableHandlerFactory<StringTunableHandler> factory =
				(StringTunableHandlerFactory) new SimpleStringTunableHandlerFactory<>(StringTunableHandlerImpl.class, String.class);
		interceptor.addTunableHandlerFactory(factory, Collections.emptyMap());
		return interceptor;
	}

	@Test
	public void testConcurrentMapArguments() throws Exception {
		var interceptor = createInterceptor();
		ExecutorService pool = Executors.newFixedThreadPool(8);
		try {
			List<Callable<ShowTask>> calls = new ArrayList<>();
			for (int i = 0; i < 4000; i++) {
				final String n = Integer.toString(i);
				calls.add(() -> {
					var task = new ShowTask();
					interceptor.writeBackTunables(task, Map.of("id", "id" + n, "title", "title" + n, "panel", "WEST", "text", "text" + n));
					return task;
				});
			}
			int i = 0;
			for (Future<ShowTask> f : pool.invokeAll(calls)) {
				ShowTask task = f.get();
				assertEquals("id" + i, task.id);
				assertEquals("title" + i, task.title);
				assertEquals("WEST", task.panel);
				assertEquals("text" + i, task.text);
				i++;
			}
		} finally {
			pool.shutdownNow();
		}
	}

	@Test
	public void testStringArgumentsDoNotLeakIntoMapCommand() {
		var interceptor = createInterceptor();
		var first = new ShowTask();
		interceptor.writeBackTunables(first, "id=\"one\" panel=\"EAST\"");
		assertEquals("one", first.id);

		var second = new ShowTask();
		interceptor.writeBackTunables(second, Map.of("id", "two", "panel", "WEST"));
		assertEquals("two", second.id);
		assertEquals("WEST", second.panel);
	}
}
