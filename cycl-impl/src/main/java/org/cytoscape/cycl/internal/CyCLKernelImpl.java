package org.cytoscape.cycl.internal;

import static org.lwjgl.opencl.CL10.*;
import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.system.MemoryUtil.memUTF8;

import java.lang.ref.Reference;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;

import org.cytoscape.cycl.CyCLException;
import org.cytoscape.cycl.CyCLKernel;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;

public class CyCLKernelImpl implements CyCLKernel
{
  private final String name;
  private final long kernel;
  private final CyCLContextImpl context;
  private boolean finalized = false;

  public CyCLKernelImpl(CyCLContextImpl context, CyCLProgramImpl program, String kernelName)
  {
    this.context = context;
    this.name = kernelName;

    long newKernel = 0;
    try (MemoryStack stack = stackPush()) {
      IntBuffer errcode = stack.callocInt(1);
      newKernel = clCreateKernel(program.getProgram(), kernelName, errcode);
      CyCLUtils.checkCLError(errcode.get(0), "clCreateKernel(" + kernelName + ")");
    } finally {
      if (newKernel == 0)
        finalized = true;
    }
    kernel = newKernel;
  }

  public long getKernel() { return kernel; }

  public void execute(long[] dimsGlobal, long[] dimsLocal, Object... args)
  {
    executeWithOffset(dimsGlobal, dimsLocal, null, args);
  }

  public void executeWithOffset(long[] dimsGlobal, long[] dimsLocal, long globalOffset[], Object... args)
  {
    if (globalOffset != null && globalOffset.length != dimsGlobal.length)
      throw new CyCLException("Global offset and global dimensions must have the same length");
    if (dimsLocal != null && dimsLocal.length != dimsGlobal.length)
      throw new CyCLException("Local and global dimensions must have the same length");

    try
    {
      // The arguments belong to the kernel, so they can't be changed by another thread until it's in the queue.
      // Different kernels don't affect each other.
      synchronized (this)
      {
        if (finalized)
          throw new CyCLException("The kernel " + name + " has been released");

        for (int i = 0; i < args.length; i++)
          setArgument(i, args[i]);

        try (MemoryStack stack = stackPush())
        {
          PointerBuffer offset = globalOffset == null ? null : stack.pointers(globalOffset);
          PointerBuffer global = stack.pointers(dimsGlobal);
          PointerBuffer local = dimsLocal == null ? null : stack.pointers(dimsLocal);
          context.check(clEnqueueNDRangeKernel(context.getQueue(), kernel, dimsGlobal.length, offset, global, local,
                                               null, null), "clEnqueueNDRangeKernel(" + name + ")");
        }
      }

      // Kernels are run one at a time. This takes a few microseconds, and means that any problem
      // is reported for the kernel that caused it.
      context.check(clFinish(context.getQueue()), "clFinish after " + name);
    }
    finally
    {
      // Don't let buffers be garbage collected while they're being used
      Reference.reachabilityFence(args);
    }
  }

  private void setArgument(int index, Object arg)
  {
    int errcode;
    if (arg instanceof CyCLLocalSizeImpl) // Local memory
      errcode = clSetKernelArg(kernel, index, ((CyCLLocalSizeImpl)arg).getSize());
    else if (arg instanceof CyCLBufferImpl)
      errcode = clSetKernelArg1p(kernel, index, ((CyCLBufferImpl)arg).getUsableMemObject());
    else if (arg instanceof Byte)
      errcode = clSetKernelArg1b(kernel, index, (Byte)arg);
    else if (arg instanceof Short)
      errcode = clSetKernelArg1s(kernel, index, (Short)arg);
    else if (arg instanceof Integer)
      errcode = clSetKernelArg1i(kernel, index, (Integer)arg);
    else if (arg instanceof Long)
      errcode = clSetKernelArg1l(kernel, index, (Long)arg);
    else if (arg instanceof Float)
      errcode = clSetKernelArg1f(kernel, index, (Float)arg);
    else if (arg instanceof Double)
      errcode = clSetKernelArg1d(kernel, index, (Double)arg);
    else
      throw new CyCLException("Argument " + index + " of the kernel " + name + " can't be used: "
                              + (arg == null ? "null" : arg.getClass().getName()));

    CyCLUtils.checkCLError(errcode, "clSetKernelArg for argument " + index + " of " + name);
  }

  public int getKernelInfoInt(int param_name) {
    try (MemoryStack stack = stackPush()) {
      IntBuffer pl = stack.mallocInt(1);
      CyCLUtils.checkCLError(clGetKernelInfo(this.kernel, param_name, pl, null), "clGetKernelInfo");
      return pl.get(0);
    }
  }

  public long getKernelInfoPointer(int param_name) {
    try (MemoryStack stack = stackPush()) {
      PointerBuffer pp = stack.mallocPointer(1);
      CyCLUtils.checkCLError(clGetKernelInfo(this.kernel, param_name, pp, null), "clGetKernelInfo");
      return pp.get(0);
    }
  }

  public String getKernelInfoStringUTF8(int param_name) {
    try (MemoryStack stack = stackPush()) {
      PointerBuffer pp = stack.mallocPointer(1);
      CyCLUtils.checkCLError(clGetKernelInfo(this.kernel, param_name, (ByteBuffer)null, pp), "clGetKernelInfo");
      int bytes = (int)pp.get(0);
      if (bytes <= 1)
        return "";

      ByteBuffer buffer = stack.malloc(bytes);
      CyCLUtils.checkCLError(clGetKernelInfo(this.kernel, param_name, buffer, null), "clGetKernelInfo");

      return memUTF8(buffer, bytes - 1);
    }
  }

  @Override
  protected synchronized void finalize()
  {
    if(finalized)
      return;
    finalized = true;
    clReleaseKernel(kernel);
  }
}
