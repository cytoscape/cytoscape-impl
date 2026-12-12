package org.cytoscape.app.internal.manager;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import org.apache.commons.io.FileUtils;
import org.cytoscape.app.internal.manager.App.AppStatus;
import org.cytoscape.app.internal.net.WebQuerier;
import org.cytoscape.app.swing.CySwingAppAdapter;
import org.cytoscape.application.CyApplicationConfiguration;
import org.cytoscape.application.CyVersion;
import org.cytoscape.event.CyEventHelper;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.osgi.framework.BundleContext;
import org.osgi.service.startlevel.StartLevel;

/*
 * #%L
 * Cytoscape App Impl (app-impl)
 * $Id:$
 * $HeadURL:$
 * %%
 * Copyright (C) 2008 - 2026 The Cytoscape Consortium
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
 * Installing an app replaces its other copies: CYTOSCAPE-12836 and CYTOSCAPE-13132.
 */
public class AppManagerReplaceTest {

	private File home;
	private AppManager appManager;

	/** An app that does nothing when loaded or started. */
	private static class TestApp extends App {
		TestApp(String name, String version, File file, AppStatus status) {
			setAppName(name);
			setVersion(version);
			setAppFile(file);
			setStatus(status);
		}

		@Override public void load(AppManager m) {}
		@Override public void start(AppManager m) {}
		@Override public void stop(AppManager m) {}
		@Override public void unload(AppManager m) {}
		@Override public boolean isCompatible(CyVersion v) { return true; }
	}

	@Before
	public void setUp() throws IOException {
		home = Files.createTempDirectory("appmanager").toFile();
		var config = mock(CyApplicationConfiguration.class);
		when(config.getConfigurationDirectoryLocation()).thenReturn(home);
		when(config.getInstallationDirectoryLocation()).thenReturn(home);

		// Start level 0: the manager doesn't load any apps by itself
		appManager = new AppManager(mock(CySwingAppAdapter.class), config, mock(CyVersion.class),
				mock(CyEventHelper.class), mock(WebQuerier.class), mock(StartLevel.class), mock(BundleContext.class));
	}

	@After
	public void tearDown() {
		FileUtils.deleteQuietly(home);
	}

	private App add(String name, String version, String dir, String fileName, AppStatus status) throws IOException {
		var file = new File(dir, fileName);
		FileUtils.writeStringToFile(file, name + " " + version, "UTF-8");
		var app = new TestApp(name, version, file, status);
		appManager.addApp(app);
		return app;
	}

	private App incoming(String name, String version) throws IOException {
		var file = new File(appManager.getDownloadedAppsPath(), name + "-" + version + ".jar");
		FileUtils.writeStringToFile(file, "new", "UTF-8");
		return new TestApp(name, version, file, null);
	}

	@Test
	public void testDisabledOlderVersionIsReplaced() throws IOException {
		var disabled = add("MyApp", "1.0.0", appManager.getDisabledAppsPath(), "MyApp-1.0.0.jar", AppStatus.DISABLED);

		appManager.replaceOtherCopies(incoming("MyApp", "2.0.0"));

		assertFalse("The disabled copy is forgotten", appManager.getApps().contains(disabled));
		assertFalse("and its file deleted", disabled.getAppFile().exists());
	}

	@Test
	public void testUninstalledCopyIsReplaced() throws IOException {
		var uninstalled = add("myapp", "2.0.0", appManager.getUninstalledAppsPath(), "MyApp-2.0.0.jar", AppStatus.UNINSTALLED);

		appManager.replaceOtherCopies(incoming("MyApp", "2.0.0"));

		assertFalse(appManager.getApps().contains(uninstalled));
		assertFalse(uninstalled.getAppFile().exists());
	}

	@Test
	public void testSameInstalledVersionLosesItsFile() throws IOException {
		var installed = add("MyApp", "1.0.0", appManager.getInstalledAppsPath(), "MyApp-1.0.0.jar", AppStatus.INSTALLED);
		var file = installed.getAppFile();

		appManager.replaceOtherCopies(incoming("MyApp", "1.0.0"));

		assertFalse("The new copy can take the file name", file.exists());
		assertTrue("The app stays registered, for the observer to reload", appManager.getApps().contains(installed));
	}

	@Test
	public void testOtherInstalledVersionIsLeftAlone() throws IOException {
		var installed = add("MyApp", "1.0.0", appManager.getInstalledAppsPath(), "MyApp-1.0.0.jar", AppStatus.INSTALLED);

		appManager.replaceOtherCopies(incoming("MyApp", "2.0.0"));

		assertTrue("Updates replace it after installing", installed.getAppFile().exists());
		assertTrue(appManager.getApps().contains(installed));
	}

	@Test
	public void testOtherAppsAreLeftAlone() throws IOException {
		var other = add("OtherApp", "1.0.0", appManager.getDisabledAppsPath(), "OtherApp-1.0.0.jar", AppStatus.DISABLED);

		appManager.replaceOtherCopies(incoming("MyApp", "1.0.0"));

		assertTrue(other.getAppFile().exists());
		assertEquals(1, appManager.getApps().size());
	}

	@Test
	public void testInstallingTheInstalledFileDoesNothing() throws IOException {
		var installed = add("MyApp", "1.0.0", appManager.getInstalledAppsPath(), "MyApp-1.0.0.jar", AppStatus.INSTALLED);
		var same = new TestApp("MyApp", "1.0.0", installed.getAppFile(), null);

		appManager.replaceOtherCopies(same);

		assertTrue(installed.getAppFile().exists());
	}
}
