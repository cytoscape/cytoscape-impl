package org.cytoscape.cycl.internal;

import static org.lwjgl.opencl.CL10.*;
import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.system.MemoryUtil.*;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;

import org.cytoscape.application.CyUserLog;
import org.cytoscape.cycl.CyCLContext;
import org.cytoscape.cycl.CyCLDevice;
import org.cytoscape.cycl.CyCLException;
import org.cytoscape.cycl.CyCLKernel;
import org.cytoscape.cycl.CyCLProgram;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


public class CyCLProgramImpl implements CyCLProgram
{
  private static final Logger logger = LoggerFactory.getLogger(CyUserLog.NAME);

  private static final int MAX_LOG_IN_MESSAGE = 2000;

  private boolean finalized = false;

  private final long program;
  private final Map<String, CyCLKernelImpl> kernels = new ConcurrentHashMap<>();

  public CyCLProgramImpl(CyCLContext context, CyCLDevice device, URL resourcePath, String[] kernelNames, HashMap<String, String> defines, boolean silentCompilation) throws IOException
  {
    this(context, device, read(resourcePath), kernelNames, defines, silentCompilation);
  }

  public CyCLProgramImpl(CyCLContext context, CyCLDevice device, String source, String[] kernelNames, HashMap<String, String> defines, boolean silentCompilation)
  {
    this(context, device, new String[] {source}, kernelNames, defines, silentCompilation);
  }

  public CyCLProgramImpl(CyCLContext context, CyCLDevice device, String sources[], String[] kernelNames, HashMap<String, String> defines, boolean silentCompilation)
  {
    boolean hasArgInfo = device instanceof CyCLDeviceImpl && ((CyCLDeviceImpl)device).supportsKernelArgInfo();
    long newProgram = NULL;
    boolean built = false;
    try (MemoryStack stack = stackPush())
    {
      IntBuffer errcode = stack.callocInt(1);
      newProgram = clCreateProgramWithSource(context.getContext(), sources, errcode);
      CyCLUtils.checkCLError(errcode.get(0), "clCreateProgramWithSource");

      // There isn't a callback, so this doesn't return until the program has been built
      int result = clBuildProgram(newProgram, device.getDevice(), getBuildOptions(defines, hasArgInfo), null, NULL);
      if (result != CL_SUCCESS)
      {
        String log = getBuildLog(newProgram, device.getDevice());
        if (!silentCompilation)
          logger.error("Could not build an OpenCL program for " + device.getName() + ":\n" + log);
        if (log.length() > MAX_LOG_IN_MESSAGE)
          log = log.substring(0, MAX_LOG_IN_MESSAGE) + "...";
        throw new CyCLException("Could not build the OpenCL program: " + CyCLUtils.getErrorName(result) + "\n" + log);
      }
      built = true;
    }
    finally
    {
      if (!built)
      {
        finalized = true;
        if (newProgram != NULL)
          clReleaseProgram(newProgram);
      }
    }
    program = newProgram;

    try
    {
      for (String kernelName : kernelNames)
        kernels.put(kernelName, new CyCLKernelImpl((CyCLContextImpl)context, this, kernelName, hasArgInfo));
    }
    catch (RuntimeException e)
    {
      finalize();
      throw e;
    }
  }

  static String read(URL resourcePath) throws IOException
  {
    try (InputStream stream = resourcePath.openStream())
    {
      return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  private static String getBuildOptions(Map<String, String> defines, boolean hasArgInfo)
  {
    StringBuilder buildOptions = new StringBuilder();
    if (hasArgInfo)
      buildOptions.append("-cl-kernel-arg-info"); // So that kernels can check their arguments
    if (defines != null)
    {
      for (Entry<String, String> entry : defines.entrySet())
      {
        buildOptions.append(" -D").append(entry.getKey());
        if (entry.getValue() != null)
          buildOptions.append("=").append(entry.getValue());
      }
    }
    return buildOptions.toString();
  }

  public long getProgram()
  {
    return program;
  }

  public CyCLKernel getKernel(String name)
  {
    return kernels.get(name);
  }

  public String getBuildInfoString(CyCLDevice device, int param_name) {
    return getBuildInfo(program, device.getDevice(), param_name);
  }

  public String getProgramBuildInfoStringASCII(long cl_device_id, int param_name) {
    return getBuildInfo(program, cl_device_id, param_name);
  }

  private static String getBuildLog(long program, long device) {
    try {
      return getBuildInfo(program, device, CL_PROGRAM_BUILD_LOG).trim();
    } catch (RuntimeException e) {
      return "(the build log isn't available)";
    }
  }

  private static String getBuildInfo(long program, long device, int param_name) {
    try (MemoryStack stack = stackPush()) {
      PointerBuffer pp = stack.mallocPointer(1);
      CyCLUtils.checkCLError(clGetProgramBuildInfo(program, device, param_name, (ByteBuffer)null, pp), "clGetProgramBuildInfo");
      int bytes = (int)pp.get(0);
      if (bytes <= 1)
        return "";

      // Not from the stack, because logs can be larger than it is
      ByteBuffer buffer = memAlloc(bytes);
      try {
        CyCLUtils.checkCLError(clGetProgramBuildInfo(program, device, param_name, buffer, null), "clGetProgramBuildInfo");
        return memUTF8(buffer, bytes - 1);
      } finally {
        memFree(buffer);
      }
    }
  }

  public int getProgramBuildInfoInt(long cl_device_id, int param_name) {
    try (MemoryStack stack = stackPush()) {
      IntBuffer pl = stack.mallocInt(1);
      CyCLUtils.checkCLError(clGetProgramBuildInfo(program, cl_device_id, param_name, pl, null), "clGetProgramBuildInfo");
      return pl.get(0);
    }
  }

  @Override
  protected synchronized void finalize()
  {
    if(finalized)
      return;
    finalized = true;

    for(CyCLKernelImpl kernel : kernels.values())
      kernel.finalize();
    clReleaseProgram(program);
  }
}
