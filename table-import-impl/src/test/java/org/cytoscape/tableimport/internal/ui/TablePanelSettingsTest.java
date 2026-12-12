package org.cytoscape.tableimport.internal.ui;

import static org.cytoscape.tableimport.internal.util.AttributeDataType.TYPE_INTEGER;
import static org.cytoscape.tableimport.internal.util.AttributeDataType.TYPE_STRING;
import static org.cytoscape.tableimport.internal.util.ImportType.TABLE_IMPORT;
import static org.cytoscape.tableimport.internal.util.SourceColumnSemantic.ATTR;
import static org.cytoscape.tableimport.internal.util.SourceColumnSemantic.KEY;
import static org.cytoscape.tableimport.internal.util.SourceColumnSemantic.NONE;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Font;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import javax.swing.SwingUtilities;

import org.cytoscape.application.CyApplicationManager;
import org.cytoscape.application.swing.CySwingApplication;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.tableimport.internal.task.TableImportContext;
import org.cytoscape.util.swing.IconManager;
import org.junit.Before;
import org.junit.Test;

/*
 * #%L
 * Cytoscape Table Import Impl (table-import-impl)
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
 * CYTOSCAPE-12903: a new import panel for the same file can be set up the way an earlier one was.
 */
public class TablePanelSettingsTest {

	// Semicolon-separated, with a line to skip, so the guessed settings differ from the ones chosen
	private static final String FILE = "# a comment\nid;year;label\nn1;2017;one\nn2;2019;two\n";

	private CyServiceRegistrar registrar;

	@Before
	public void setUp() {
		System.setProperty("java.awt.headless", "true");
		registrar = mock(CyServiceRegistrar.class);
		var iconManager = mock(IconManager.class);
		when(iconManager.getIconFont(org.mockito.ArgumentMatchers.anyFloat())).thenReturn(new Font(Font.DIALOG, Font.PLAIN, 12));
		when(registrar.getService(IconManager.class)).thenReturn(iconManager);
		when(registrar.getService(CyApplicationManager.class)).thenReturn(mock(CyApplicationManager.class));
		when(registrar.getService(CySwingApplication.class)).thenReturn(mock(CySwingApplication.class));
	}

	private ImportTablePanel newPanel() throws Exception {
		var holder = new ImportTablePanel[1];
		var error = new Exception[1];
		SwingUtilities.invokeAndWait(() -> {
			try {
				holder[0] = new ImportTablePanel(TABLE_IMPORT, new ByteArrayInputStream(FILE.getBytes(StandardCharsets.UTF_8)),
						"txt", null, new TableImportContext(), registrar);
			} catch (Exception e) {
				error[0] = e;
			}
		});
		if (error[0] != null)
			throw error[0];
		return holder[0];
	}

	@Test
	public void testSettingsCarryOverToANewPanel() throws Exception {
		var chosen = new TablePanelSettings(
				List.of(";"),
				'.',
				"#",
				1,
				true,
				null,
				new String[] { "id", "year", "renamed" },
				new org.cytoscape.tableimport.internal.util.SourceColumnSemantic[] { KEY, ATTR, NONE },
				new org.cytoscape.tableimport.internal.util.AttributeDataType[] { TYPE_STRING, TYPE_INTEGER, TYPE_STRING },
				new String[] { null, null, null },
				new String[] { null, null, null }
		);

		var panel = newPanel();
		var result = new TablePanelSettings[2];
		SwingUtilities.invokeAndWait(() -> {
			result[0] = panel.getPanelSettings();
			panel.applyPanelSettings(chosen);
			result[1] = panel.getPanelSettings();
		});
		var guessed = result[0];
		var applied = result[1];

		// Without the settings the panel guesses differently
		assertFalse(guessed.delimiters().equals(chosen.delimiters()) && guessed.columnNames().length == 3
				&& java.util.Arrays.equals(guessed.types(), chosen.types()));

		assertEquals(List.of(";"), applied.delimiters());
		assertEquals("#", applied.commentPrefix());
		assertEquals(true, applied.firstRowNames());
		assertArrayEquals(new String[] { "id", "year", "renamed" }, applied.columnNames());
		assertArrayEquals(chosen.types(), applied.types());
		assertArrayEquals(chosen.dataTypes(), applied.dataTypes());

		// And what the import will use
		var amp = new org.cytoscape.tableimport.internal.reader.AttributeMappingParameters[1];
		SwingUtilities.invokeAndWait(() -> {
			try {
				amp[0] = panel.getAttributeMappingParameters();
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		});
		assertEquals(0, amp[0].getKeyIndex());
		assertEquals(List.of(";"), amp[0].getDelimiters());
	}

	@Test
	public void testColumnSettingsAreSkippedWhenTheColumnsChanged() throws Exception {
		var other = new TablePanelSettings(List.of(";"), '.', "#", 1, true, null,
				new String[] { "a", "b" },
				new org.cytoscape.tableimport.internal.util.SourceColumnSemantic[] { NONE, KEY },
				new org.cytoscape.tableimport.internal.util.AttributeDataType[] { TYPE_INTEGER, TYPE_INTEGER },
				new String[2], new String[2]);

		var panel = newPanel();
		var result = new TablePanelSettings[1];
		SwingUtilities.invokeAndWait(() -> {
			panel.applyPanelSettings(other);
			result[0] = panel.getPanelSettings();
		});

		// The file has three columns, not two: the delimiter applies, but the column choices don't
		assertEquals(3, result[0].columnNames().length);
		assertEquals("id", result[0].columnNames()[0]);
	}
}
