package org.cytoscape.io.internal.read;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class GenericReaderManagerTest {

	@Test
	public void testGetExtension() {
		assertEquals("sif", GenericReaderManager.getExtension("file:/home/me/my.network.sif"));
		assertEquals("sif", GenericReaderManager.getExtension("file:/C:/data/network.sif"));
		assertEquals("sif", GenericReaderManager.getExtension("http://host/a:b.sif"));
		assertEquals("", GenericReaderManager.getExtension("http://host.org/network"));
		assertEquals("", GenericReaderManager.getExtension("file:/data.d/network"));
		assertEquals("", GenericReaderManager.getExtension("network."));
		assertEquals("", GenericReaderManager.getExtension(""));
	}
}
