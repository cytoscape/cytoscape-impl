package org.cytoscape.cycl.internal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;

import org.cytoscape.application.CyApplicationConfiguration;
import org.cytoscape.application.CyUserLog;
import org.cytoscape.cycl.CyCLDevice;
import org.cytoscape.property.CyProperty;
import org.lwjgl.opencl.CL;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


/***
 * Central OpenCL service that is initialized on startup and stores all available devices.
 * 
 * @author Dimitry Tegunov
 *
 */
public class CyCL 
{
	private static final Logger logger = LoggerFactory.getLogger(CyUserLog.NAME);

	private static final Object initSync = new Object();

	// The list is replaced instead of changed, so it can be used while the preferred device is being changed
	private static volatile List<CyCLDevice> devices = Collections.emptyList();
	private static volatile boolean isInitialized = false;

	/** @return a copy of the list of devices, with the preferred or fastest one first */
	public static List<CyCLDevice> getDevices()
	{
		return new ArrayList<>(devices);
	}

	/**
	 * Loads all necessary native libraries, initializes LWJGL and populates the device list.
	 * Should be called only once on startup.
	 * 
	 * @param applicationConfig Instance of Cytoscape's application configuration service
	 * @param propertyService Instance of Cytoscape's property service for cyPropertyName=cytoscape3.props
	 * @return True if initialized correctly; false otherwise
	 */
	public static boolean initialize(CyApplicationConfiguration applicationConfig, CyProperty<Properties> propertyService)
	{
		synchronized (initSync)
		{
			if (isInitialized)
				return true;

			try
			{
				CL.destroy();
				CL.create();

				// Populate device list
				String preferredDevice = propertyService.getProperties().getProperty("opencl.device.preferred", "");
				List<CyCLDevice> found = CyCLDeviceImpl.getAll(preferredDevice);
				if (found.isEmpty())
					return false;

				devices = found;
			}
			catch (UnsatisfiedLinkError e)
			{
				// This is normal for computers without any OpenCL drivers
				logger.info("OpenCL isn't available: " + e.getMessage());
				return false;
			}
			catch (Throwable e)
			{
				logger.warn("Could not initialize OpenCL", e);
				return false;
			}

			isInitialized = true;

			return true;
		}
	}

	public static boolean isInitialized() { return isInitialized; }

	public static void makePreferred(String name)
	{
		synchronized (initSync)
		{
			List<CyCLDevice> changed = getDevices();
			for (CyCLDevice device : changed)
			{
				if (device.getName().equals(name))
				{
					changed.remove(device);
					changed.add(0, device);
					devices = changed;
					return;
				}
			}
		}
	}
}
