package org.cytoscape.cycl.internal;

import static org.lwjgl.opencl.CL10.*;
import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.system.MemoryUtil.*;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;

import org.cytoscape.application.CyUserLog;
import org.cytoscape.cycl.CyCLPlatform;
import org.lwjgl.PointerBuffer;
import org.lwjgl.opencl.CL;
import org.lwjgl.opencl.CLCapabilities;
import org.lwjgl.system.MemoryStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

class CyCLPlatformImpl implements CyCLPlatform {
  private static final Logger logger = LoggerFactory.getLogger(CyUserLog.NAME);

  // Returned by the OpenCL loader if there aren't any drivers
  private static final int CL_PLATFORM_NOT_FOUND_KHR = -1001;

  private static List<CyCLPlatform> allPlatforms = null;

  private final long cl_platform_id;
  private final String name;
  private CLCapabilities capabilities = null;

  public CyCLPlatformImpl(long platform) {
    this.cl_platform_id = platform;
    name = this.getPlatformInfoStringUTF8(CL_PLATFORM_NAME);
  }

  long getId() { return cl_platform_id; }

  public String getName() { return name; }

  public synchronized CLCapabilities getCapabilities() {
    if (capabilities == null)
      capabilities = CL.createPlatformCapabilities(cl_platform_id);
    return capabilities;
  }

  public long[] getDevices(int type) {
    try (MemoryStack stack = stackPush()) {
      IntBuffer pi = stack.callocInt(1);

      // Get the number of devices
      int errcode = clGetDeviceIDs(cl_platform_id, type, null, pi);
      if (errcode == CL_DEVICE_NOT_FOUND || (errcode == CL_SUCCESS && pi.get(0) == 0))
        return null;
      CyCLUtils.checkCLError(errcode, "clGetDeviceIDs");

      PointerBuffer devices = stack.mallocPointer(pi.get(0));
      CyCLUtils.checkCLError(clGetDeviceIDs(cl_platform_id, type, devices, (IntBuffer)null), "clGetDeviceIDs");

      long[] device_ids = new long[devices.capacity()];
      devices.get(device_ids);
      return device_ids;
    }
  }

  public String getPlatformInfoStringASCII(int param_name) {
    return getPlatformInfoStringUTF8(param_name); // ASCII is a subset of UTF8
  }

  public String getPlatformInfoStringUTF8(int param_name) {
    try (MemoryStack stack = stackPush()) {
      PointerBuffer pp = stack.mallocPointer(1);
      CyCLUtils.checkCLError(clGetPlatformInfo(cl_platform_id, param_name, (ByteBuffer)null, pp), "clGetPlatformInfo");
      int bytes = (int)pp.get(0);
      if (bytes <= 1)
        return "";

      // Not from the stack, because the list of extensions can be long
      ByteBuffer buffer = memAlloc(bytes);
      try {
        CyCLUtils.checkCLError(clGetPlatformInfo(cl_platform_id, param_name, buffer, null), "clGetPlatformInfo");
        return memUTF8(buffer, bytes - 1);
      } finally {
        memFree(buffer);
      }
    }
  }

  /** @return all of the platforms, which can be an empty list */
  public static synchronized List<CyCLPlatform> getPlatforms() {
    if (allPlatforms != null) return allPlatforms;

    List<CyCLPlatform> found = new ArrayList<>();
    try (MemoryStack stack = stackPush()) {
      IntBuffer pi = stack.callocInt(1);
      int errcode = clGetPlatformIDs(null, pi);
      if (errcode != CL_PLATFORM_NOT_FOUND_KHR)
        CyCLUtils.checkCLError(errcode, "clGetPlatformIDs");

      if (errcode == CL_SUCCESS && pi.get(0) > 0) {
        PointerBuffer platforms = stack.mallocPointer(pi.get(0));
        CyCLUtils.checkCLError(clGetPlatformIDs(platforms, (IntBuffer)null), "clGetPlatformIDs");

        for (int p = 0; p < platforms.capacity(); p++) {
          try {
            found.add(new CyCLPlatformImpl(platforms.get(p)));
          } catch (RuntimeException e) {
            logger.warn("Skipping an OpenCL platform that isn't working", e);
          }
        }
      }
    }

    allPlatforms = found;
    return allPlatforms;
  }
}
