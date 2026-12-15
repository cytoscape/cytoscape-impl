package org.cytoscape.cycl.internal;

import static org.lwjgl.opencl.CL10.*;
import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.system.MemoryUtil.*;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.cytoscape.application.CyUserLog;
import org.cytoscape.cycl.CyCLContext;
import org.cytoscape.cycl.CyCLDevice;
import org.cytoscape.cycl.CyCLPlatform;
import org.lwjgl.PointerBuffer;
import org.lwjgl.opencl.CLContextCallback;
import org.lwjgl.system.MemoryStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CyCLContextImpl implements CyCLContext
{
  private static final Logger logger = LoggerFactory.getLogger(CyUserLog.NAME);

  private final long context;
  private final long queue;

  // The driver can call this at any time, so it can't be freed until the context is released
  private final CLContextCallback callback;

  // There's never more of these than the number of threads that have copied data at the same time
  private final Queue<Staging> stagings = new ConcurrentLinkedQueue<>();

  private volatile boolean broken = false;
  private boolean finalized = false;

  public CyCLContextImpl(CyCLPlatform platform, CyCLDevice device)
  {
    this(((CyCLPlatformImpl)platform).getId(), device.getDevice());
  }

  CyCLContextImpl(long platform, long device)
  {
    callback = CLContextCallback.create((errinfo, private_info, cb, user_data) ->
      logger.warn("OpenCL reported: " + memUTF8Safe(errinfo)));

    long newContext = NULL;
    long newQueue = NULL;
    try (MemoryStack stack = stackPush()) {
      IntBuffer errcode_ret = stack.callocInt(1);
      PointerBuffer ctxProps = stack.pointers(CL_CONTEXT_PLATFORM, platform, NULL);
      newContext = clCreateContext(ctxProps, device, callback, NULL, errcode_ret);
      CyCLUtils.checkCLError(errcode_ret.get(0), "clCreateContext");

      newQueue = clCreateCommandQueue(newContext, device, NULL, errcode_ret);
      CyCLUtils.checkCLError(errcode_ret.get(0), "clCreateCommandQueue");
    } finally {
      if (newQueue == NULL) {
        finalized = true;
        if (newContext != NULL)
          clReleaseContext(newContext);
        callback.free();
      }
    }
    context = newContext;
    queue = newQueue;
  }

  public long getContext()
  {
    return context;
  }

  public long getQueue()
  {
    return queue;
  }

  /**
   * Throws an exception if there was an error. This should be used for anything that involves the queue, because
   * some errors, such as a kernel using memory outside of its buffers, stop the queue from ever working again.
   */
  void check(int errcode, String callName)
  {
    if (errcode == CL_SUCCESS)
      return;

    if (!broken && clFinish(queue) != CL_SUCCESS)
      broken = true;
    CyCLUtils.checkCLError(errcode, callName);
  }

  /** Waits for everything in the queue to finish, and throws an exception if any of it failed */
  void finish()
  {
    check(clFinish(queue), "clFinish");
  }

  /** @return true if nothing can be run in this context any more */
  boolean isBroken()
  {
    return broken;
  }

  /**
   * Native memory that arrays are copied through, which is reused because it's slow to create. It's allocated by the
   * driver if possible, because devices can read and write that faster.
   */
  static final class Staging
  {
    static final int SIZE = 1 << 20;

    final ByteBuffer buffer;
    private final long memObject; // NULL if it was allocated here

    private Staging(ByteBuffer buffer, long memObject)
    {
      this.buffer = buffer;
      this.memObject = memObject;
    }

    private void free()
    {
      if (memObject == NULL)
        memFree(buffer);
      else
        clReleaseMemObject(memObject);
    }
  }

  /** @return memory that only the caller uses until it's given back to {@link #returnStaging} */
  Staging takeStaging()
  {
    Staging staging = stagings.poll();
    if (staging != null)
      return staging;

    try (MemoryStack stack = stackPush()) {
      IntBuffer errcode = stack.callocInt(1);
      long memObject = clCreateBuffer(context, CL_MEM_READ_WRITE | CL_MEM_ALLOC_HOST_PTR, Staging.SIZE, errcode);
      if (errcode.get(0) == CL_SUCCESS) {
        ByteBuffer mapped = clEnqueueMapBuffer(queue, memObject, true, CL_MAP_READ | CL_MAP_WRITE, 0, Staging.SIZE,
                                               null, null, errcode, null);
        if (errcode.get(0) == CL_SUCCESS && mapped != null)
          return new Staging(mapped.order(ByteOrder.nativeOrder()), memObject);
        clReleaseMemObject(memObject);
      }
    }
    return new Staging(memAlloc(Staging.SIZE), NULL);
  }

  void returnStaging(Staging staging)
  {
    stagings.add(staging);
  }

  @Override
  protected synchronized void finalize()
  {
    if(finalized)
      return;
    finalized = true;

    for (Staging staging : stagings)
      staging.free();
    clReleaseCommandQueue(queue);
    // Buffers and programs keep the context alive, so this might not be the last reference to it. If it
    // isn't, the callback could still be used, and leaking it is better than crashing.
    boolean last = getReferenceCount() == 1;
    clReleaseContext(context);
    if (last)
      callback.free();
  }

  private int getReferenceCount()
  {
    try (MemoryStack stack = stackPush()) {
      IntBuffer count = stack.callocInt(1);
      return clGetContextInfo(context, CL_CONTEXT_REFERENCE_COUNT, count, null) == CL_SUCCESS ? count.get(0) : 0;
    }
  }
}
