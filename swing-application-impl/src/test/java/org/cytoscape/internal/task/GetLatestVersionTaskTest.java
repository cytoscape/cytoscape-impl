package org.cytoscape.internal.task;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import org.cytoscape.property.CyProperty;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.work.TaskMonitor;
import org.cytoscape.work.TaskMonitor.Level;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.sun.net.httpserver.HttpServer;

public class GetLatestVersionTaskTest {

	private final TaskMonitor tm = mock(TaskMonitor.class);
	private CyServiceRegistrar registrar;
	private HttpServer server;
	private volatile String userAgent;

	@Before
	@SuppressWarnings("unchecked")
	public void setUp() throws Exception {
		CyProperty<Properties> props = mock(CyProperty.class);
		when(props.getProperties()).thenReturn(new Properties());
		registrar = mock(CyServiceRegistrar.class);
		when(registrar.getService(CyProperty.class, "(cyPropertyName=cytoscape3.props)")).thenReturn(props);

		server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.start();
	}

	@After
	public void tearDown() {
		server.stop(0);
	}

	private void respond(int status, String html) {
		server.createContext("/", exchange -> {
			userAgent = exchange.getRequestHeaders().getFirst("User-Agent");
			byte[] body = html.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().set("Content-Type", "text/html");
			exchange.sendResponseHeaders(status, body.length);
			exchange.getResponseBody().write(body);
			exchange.close();
		});
	}

	private String run(int port) throws Exception {
		String url = "http://" + InetAddress.getLoopbackAddress().getHostAddress() + ":" + port + "/news.html";
		GetLatestVersionTask task = new GetLatestVersionTask(registrar, "3.11.0", url);
		task.run(tm);
		return task.getLatestVersion();
	}

	@Test
	public void testReadsVersion() throws Exception {
		respond(200, "<html><head><META charset=utf-8><meta name=\"other\" content=\"1\">"
				+ "<meta name=\"latestVersion\" content=\"3.10.4\"></head><body></body></html>");

		assertEquals("3.10.4", run(server.getAddress().getPort()));
		assertEquals("Cytoscape v3.11.0", userAgent.substring(0, 17));
		verify(tm, never()).showMessage(any(), anyString());
	}

	@Test
	public void testServerError() throws Exception {
		respond(500, "<meta name=\"latestVersion\" content=\"3.10.4\">");

		assertNull(run(server.getAddress().getPort()));
		verify(tm).showMessage(eq(Level.ERROR), contains("500"));
	}

	@Test
	public void testCannotConnect() throws Exception {
		int port = server.getAddress().getPort();
		server.stop(0);

		assertNull(run(port));
		verify(tm).showMessage(eq(Level.WARN), contains("check your Internet connection"));
	}

	@Test(timeout = 20000)
	public void testServerDoesNotAnswer() throws Exception {
		// Accepts the connection (in the backlog) but never replies
		try (ServerSocket silent = new ServerSocket(0, 5, InetAddress.getLoopbackAddress())) {
			assertNull(run(silent.getLocalPort()));
		}
		verify(tm).showMessage(eq(Level.WARN), contains("Timed out"));
	}
}
