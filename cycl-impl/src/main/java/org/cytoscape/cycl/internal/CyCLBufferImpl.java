package org.cytoscape.cycl.internal;

import static org.lwjgl.opencl.CL10.*;
import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.system.MemoryUtil.memSet;

import java.lang.ref.Reference;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;

import org.cytoscape.cycl.CyCLBuffer;
import org.cytoscape.cycl.CyCLContext;
import org.cytoscape.cycl.CyCLException;
import org.cytoscape.cycl.Sizeof;
import org.cytoscape.cycl.internal.CyCLContextImpl.Staging;
import org.lwjgl.BufferUtils;
import org.lwjgl.system.MemoryStack;

/***
 * Provides functionality associated with an OpenCL memory object.
 * 
 * @author Dimitry Tegunov
 *
 */
public class CyCLBufferImpl implements CyCLBuffer 
{
  /** The flags that can be used as they are. See {@link #create} */
  private static final long USABLE_FLAGS = ~(long)(CL_MEM_READ_ONLY | CL_MEM_WRITE_ONLY | CL_MEM_READ_WRITE |
                                                   CL_MEM_USE_HOST_PTR | CL_MEM_COPY_HOST_PTR);

  /** Copies elements between an array and the start of a native buffer */
  private interface Copier
  {
    void copy(ByteBuffer buffer, int position, int length);
  }

  private final CyCLContextImpl context;
  private final Class<?> type;
  private final int elements;
  private final long memObject;

  // Only created if it's asked for
  private ByteBuffer buffer;
  private boolean bufferIsOld;

  private boolean finalized;

  /***
   * Allocates [sizeof(type) * elements] bytes in device memory without copying any host data
   * 
   * @param context The context of the device where the memory should be allocated
   * @param type Element type
   * @param elements Number of elements
   */
  public CyCLBufferImpl(CyCLContext context, Class<?> type, int elements)
  {
    this(context, type, elements, CL_MEM_READ_WRITE);
  }

  /***
   * Allocates [sizeof(type) * elements] bytes in device memory. It's only cleared if the bits include
   * CL_MEM_USE_HOST_PTR or CL_MEM_COPY_HOST_PTR.
   */
  public CyCLBufferImpl(CyCLContext context, Class<?> type, int elements, int bits) {
    this(context, type, elements, (bits & (CL_MEM_USE_HOST_PTR | CL_MEM_COPY_HOST_PTR)) == 0 ? null :
         (to, at, n) -> memSet(to, 0), bits);
  }

  public CyCLBufferImpl(CyCLContext context, byte[] data, int bits)
  {
    this(context, byte.class, data.length, (to, at, n) -> to.put(data, at, n), bits);
  }

  public CyCLBufferImpl(CyCLContext context, short[] data, int bits)
  {
    this(context, short.class, data.length, (to, at, n) -> to.asShortBuffer().put(data, at, n), bits);
  }

  public CyCLBufferImpl(CyCLContext context, int[] data, int bits)
  {
    this(context, int.class, data.length, (to, at, n) -> to.asIntBuffer().put(data, at, n), bits);
  }

  public CyCLBufferImpl(CyCLContext context, long[] data, int bits)
  {
    this(context, long.class, data.length, (to, at, n) -> to.asLongBuffer().put(data, at, n), bits);
  }

  public CyCLBufferImpl(CyCLContext context, float[] data, int bits)
  {
    this(context, float.class, data.length, (to, at, n) -> to.asFloatBuffer().put(data, at, n), bits);
  }

  public CyCLBufferImpl(CyCLContext context, double[] data, int bits)
  {
    this(context, double.class, data.length, (to, at, n) -> to.asDoubleBuffer().put(data, at, n), bits);
  }

  private CyCLBufferImpl(CyCLContext context, Class<?> type, int elements, Copier initialData, int bits)
  {
    this.context = (CyCLContextImpl)context;
    this.type = type;
    this.elements = elements;

    long size = (long)elementSize() * elements;
    if (elements < 0 || size > Integer.MAX_VALUE)
    {
      finalized = true;
      throw new CyCLException("An OpenCL buffer can't have " + elements + " elements of " + elementSize() + " bytes");
    }

    long newObject = 0;
    try
    {
      newObject = create(context, size, bits);
    }
    finally
    {
      if (newObject == 0)
        finalized = true;
    }
    memObject = newObject;

    if (initialData != null)
    {
      try
      {
        write(initialData, elements, 0);
      }
      catch (RuntimeException e)
      {
        finalize();
        throw e;
      }
    }
  }

  /**
   * The flags for read only, write only and host memory are ignored. OpenCL's "read only" is for memory that kernels
   * don't write to, but "read buffers" here are the ones that kernels do write to, and some devices enforce it. Host
   * memory is copied instead of shared, because kernels can be much slower if they need to use it.
   */
  private static long create(CyCLContext context, long size, int bits)
  {
    try (MemoryStack stack = stackPush())
    {
      IntBuffer errcode = stack.callocInt(1);
      long object = clCreateBuffer(context.getContext(), (bits & USABLE_FLAGS) | CL_MEM_READ_WRITE,
                                   Math.max(size, 1), errcode); // OpenCL doesn't allow empty buffers
      CyCLUtils.checkCLError(errcode.get(0), "clCreateBuffer for " + size + " bytes");
      return object;
    }
  }

  /***
   * Returns the number of bytes associated with the CyCLBuffer's element type.
   * 
   * @return sizeof(type)
   */
  public int elementSize()
  {
    if(type == char.class)
      return Sizeof.cl_char;
    else if(type == byte.class)
      return Sizeof.cl_char;
    else if(type == short.class)
      return Sizeof.cl_short;
    else if(type == float.class)
      return Sizeof.cl_float;
    else if(type == int.class)
      return Sizeof.cl_int;
    else if(type == double.class)
      return Sizeof.cl_double;
    else if(type == long.class)
      return Sizeof.cl_long;
    else
      return 1;
  }
  
  /***
   * Returns the overall buffer size in bytes.
   * 
   * @return sizeof(type) * elements
   */
  public int sizeInBytes()
  {
    return elementSize() * elements;
  }

  /**
   * Copies an array to the device. It's copied through native memory in parts, which is several times faster than
   * giving a large array to the driver, and doesn't need native memory for all of it. While one half of the native
   * memory is being filled, the other is being sent.
   */
  private void write(Copier copier, int length, int elementSize, long offset)
  {
    long object = checkRange((long)length * elementSize, offset);
    Staging staging = context.takeStaging();
    try
    {
      int step = Staging.SIZE / 2 / elementSize;
      int half = 0;
      for (int at = 0; at < length; at += step)
      {
        int n = Math.min(step, length - at);
        ByteBuffer part = getHalf(staging, half, n * elementSize);
        copier.copy(part, at, n);
        part.rewind();

        if (at > 0)
          context.finish(); // The other half will be used next
        context.check(clEnqueueWriteBuffer(context.getQueue(), object, at + n == length, offset + (long)at * elementSize,
                                           part, null, null), "clEnqueueWriteBuffer");
        clFlush(context.getQueue());
        half = 1 - half;
      }
      setBufferIsOld();
    }
    finally
    {
      release(staging);
    }
  }

  private void write(Copier copier, int length, long offset)
  {
    write(copier, length, elementSize(), offset);
  }

  /** Copies an array from the device, in the same way as {@link #write} */
  private void read(Copier copier, int length, int elementSize, long offset)
  {
    long object = checkRange((long)length * elementSize, offset);
    Staging staging = context.takeStaging();
    try
    {
      int step = Staging.SIZE / 2 / elementSize;
      int half = 0;
      ByteBuffer part = enqueueRead(object, staging, half, 0, length, step, elementSize, offset);
      for (int at = 0; at < length; at += step)
      {
        context.finish();
        half = 1 - half;
        ByteBuffer next = enqueueRead(object, staging, half, at + step, length, step, elementSize, offset);
        copier.copy(part, at, Math.min(step, length - at));
        part = next;
      }
      setBufferIsOld();
    }
    finally
    {
      release(staging);
    }
  }

  private ByteBuffer enqueueRead(long object, Staging staging, int half, long at, int length, int step,
                                 int elementSize, long offset)
  {
    if (at >= length)
      return null;
    ByteBuffer part = getHalf(staging, half, (int)Math.min(step, length - at) * elementSize);
    context.check(clEnqueueReadBuffer(context.getQueue(), object, false, offset + at * elementSize, part, null, null),
                  "clEnqueueReadBuffer");
    clFlush(context.getQueue());
    return part;
  }

  private static ByteBuffer getHalf(Staging staging, int half, int bytes)
  {
    ByteBuffer part = staging.buffer.duplicate().order(staging.buffer.order());
    part.position(half * (Staging.SIZE / 2)).limit(half * (Staging.SIZE / 2) + bytes);
    return part.slice().order(staging.buffer.order());
  }

  private void release(Staging staging)
  {
    // If there was an exception, the device could still be using it
    clFinish(context.getQueue());
    context.returnStaging(staging);
    Reference.reachabilityFence(this);
  }

  private long checkRange(long bytes, long offset)
  {
    if (offset < 0 || bytes < 0 || offset + bytes > sizeInBytes())
      throw new CyCLException("Can't copy " + bytes + " bytes at offset " + offset + " of an OpenCL buffer with " +
                              sizeInBytes() + " bytes");
    return getUsableMemObject();
  }

  /** The length was ignored before, so some apps might use one that's too large, such as the size in bytes */
  private static int getLength(int length, int arrayLength)
  {
    return Math.min(length, arrayLength);
  }

  /***
   * Copies data from host to device memory.
   * 
   * @param data Data to be copied
   * @param length Number of elements to be copied
   * @param offset Offset in bytes from the device memory's start
   */
  public void setFromHost(byte[] data, int length, int offset)
  {
    write((to, at, n) -> to.put(data, at, n), getLength(length, data.length), Byte.BYTES, offset);
  }

  /***
   * Copies data from host to device memory.
   * 
   * @param data Data to be copied
   * @param length Number of elements to be copied
   * @param offset Offset in bytes from the device memory's start
   */
  public void setFromHost(short[] data, int length, int offset)
  {
    write((to, at, n) -> to.asShortBuffer().put(data, at, n), getLength(length, data.length), Short.BYTES, offset);
  }

  /***
   * Copies data from host to device memory.
   * 
   * @param data Data to be copied
   * @param length Number of elements to be copied
   * @param offset Offset in bytes from the device memory's start
   */
  public void setFromHost(int[] data, int length, int offset)
  {
    write((to, at, n) -> to.asIntBuffer().put(data, at, n), getLength(length, data.length), Integer.BYTES, offset);
  }

  /***
   * Copies data from host to device memory.
   * 
   * @param data Data to be copied
   * @param length Number of elements to be copied
   * @param offset Offset in bytes from the device memory's start
   */
  public void setFromHost(long[] data, int length, int offset)
  {
    write((to, at, n) -> to.asLongBuffer().put(data, at, n), getLength(length, data.length), Long.BYTES, offset);
  }

  /***
   * Copies data from host to device memory.
   * 
   * @param data Data to be copied
   * @param length Number of elements to be copied
   * @param offset Offset in bytes from the device memory's start
   */
  public void setFromHost(float[] data, int length, int offset)
  {
    write((to, at, n) -> to.asFloatBuffer().put(data, at, n), getLength(length, data.length), Float.BYTES, offset);
  }

  /***
   * Copies data from host to device memory.
   * 
   * @param data Data to be copied
   * @param length Number of elements to be copied
   * @param offset Offset in bytes from the device memory's start
   */
  public void setFromHost(double[] data, int length, int offset)
  {
    write((to, at, n) -> to.asDoubleBuffer().put(data, at, n), getLength(length, data.length), Double.BYTES, offset);
  }

  /***
   * Copies data from host to device memory.
   * 
   * @param data Data to be copied
   */
  public void setFromHost(byte[] data)
  {
    setFromHost(data, data.length, 0);
  }

  /***
   * Copies data from host to device memory.
   * 
   * @param data Data to be copied
   */
  public void setFromHost(short[] data)
  {
    setFromHost(data, data.length, 0);
  }

  /***
   * Copies data from host to device memory.
   * 
   * @param data Data to be copied
   */
  public void setFromHost(int[] data)
  {
    setFromHost(data, data.length, 0);
  }

  /***
   * Copies data from host to device memory.
   * 
   * @param data Data to be copied
   */
  public void setFromHost(long[] data)
  {
    setFromHost(data, data.length, 0);
  }

  /***
   * Copies data from host to device memory.
   * 
   * @param data Data to be copied
   */
  public void setFromHost(float[] data)
  {
    setFromHost(data, data.length, 0);
  }

  /***
   * Copies data from host to device memory.
   * 
   * @param data Data to be copied
   */
  public void setFromHost(double[] data)
  {
    setFromHost(data, data.length, 0);
  }

  /***
   * Copies data from another device buffer to this one.
   * 
   * @param src Device buffer with the source data
   * @param bytes Amount of bytes to be copied
   * @param offsetSrc Offset in bytes from the start of the source buffer
   * @param offsetDst Offset in bytes from the start of the destination buffer
   */
  public void setFromDevice(CyCLBuffer src, long bytes, long offsetSrc, long offsetDst)
  {
    long to = checkRange(bytes, offsetDst);
    long from = ((CyCLBufferImpl)src).checkRange(bytes, offsetSrc);
    if (bytes == 0)
      return;
    context.check(clEnqueueCopyBuffer(context.getQueue(), from, to, offsetSrc, offsetDst, bytes, null, null),
                  "clEnqueueCopyBuffer");
    setBufferIsOld();
    Reference.reachabilityFence(src);
    Reference.reachabilityFence(this);
  }

  /***
   * Copies data from another device buffer to this one.
   * 
   * @param src Device buffer with the source data
   */
  public void setFromDevice(CyCLBuffer src)
  {
    setFromDevice(src, sizeInBytes(), 0, 0);
  }

  /***
   * Copies data from device memory to the start of the buffer returned by {@link #getBuffer}.
   *
   * @param offset Offset in bytes from the start of the device buffer
   */
  public synchronized void getFromDevice(long offset)
  {
    long object = checkRange(0, offset);
    if (buffer == null)
      buffer = BufferUtils.createByteBuffer(sizeInBytes());

    ByteBuffer target = buffer.duplicate();
    target.clear().limit((int)(sizeInBytes() - offset));
    if (target.hasRemaining())
      context.check(clEnqueueReadBuffer(context.getQueue(), object, true, offset, target, null, null),
                    "clEnqueueReadBuffer");
    bufferIsOld = false;
    Reference.reachabilityFence(this);
  }
  
  /***
   * Copies data from device to host memory.
   * 
   * @param data Array that the data will be copied to
   * @param length Number of elements
   * @param offset Offset in bytes from the start of the device buffer
   */
  public void getFromDevice(byte[] data, int length, int offset)
  {
    read((from, at, n) -> from.get(data, at, n), getLength(length, data.length), Byte.BYTES, offset);
  }

  /***
   * Copies data from device to host memory.
   * 
   * @param data Array that the data will be copied to
   * @param length Number of elements
   * @param offset Offset in bytes from the start of the device buffer
   */
  public void getFromDevice(short[] data, int length, int offset)
  {
    read((from, at, n) -> from.asShortBuffer().get(data, at, n), getLength(length, data.length), Short.BYTES, offset);
  }

  /***
   * Copies data from device to host memory.
   * 
   * @param data Array that the data will be copied to
   * @param length Number of elements
   * @param offset Offset in bytes from the start of the device buffer
   */
  public void getFromDevice(int[] data, int length, int offset)
  {
    read((from, at, n) -> from.asIntBuffer().get(data, at, n), getLength(length, data.length), Integer.BYTES, offset);
  }

  /***
   * Copies data from device to host memory.
   * 
   * @param data Array that the data will be copied to
   * @param length Number of elements
   * @param offset Offset in bytes from the start of the device buffer
   */
  public void getFromDevice(long[] data, int length, int offset)
  {
    read((from, at, n) -> from.asLongBuffer().get(data, at, n), getLength(length, data.length), Long.BYTES, offset);
  }

  /***
   * Copies data from device to host memory.
   * 
   * @param data Array that the data will be copied to
   * @param length Number of elements
   * @param offset Offset in bytes from the start of the device buffer
   */
  public void getFromDevice(float[] data, int length, int offset)
  {
    read((from, at, n) -> from.asFloatBuffer().get(data, at, n), getLength(length, data.length), Float.BYTES, offset);
  }

  /***
   * Copies data from device to host memory.
   * 
   * @param data Array that the data will be copied to
   * @param length Number of elements
   * @param offset Offset in bytes from the start of the device buffer
   */
  public void getFromDevice(double[] data, int length, int offset)
  {
    read((from, at, n) -> from.asDoubleBuffer().get(data, at, n), getLength(length, data.length), Double.BYTES, offset);
  }

  /***
   * Copies data from device to host memory.
   * 
   * @param data Array that the data will be copied to
   */
  public void getFromDevice(byte[] data)
  {
    getFromDevice(data, data.length, 0);
  }

  /***
   * Copies data from device to host memory.
   * 
   * @param data Array that the data will be copied to
   */
  public void getFromDevice(short[] data)
  {
    getFromDevice(data, data.length, 0);
  }

  /***
   * Copies data from device to host memory.
   * 
   * @param data Array that the data will be copied to
   */
  public void getFromDevice(int[] data)
  {
    getFromDevice(data, data.length, 0);
  }

  /***
   * Copies data from device to host memory.
   * 
   * @param data Array that the data will be copied to
   */
  public void getFromDevice(long[] data)
  {
    getFromDevice(data, data.length, 0);
  }

  /***
   * Copies data from device to host memory.
   * 
   * @param data Array that the data will be copied to
   */
  public void getFromDevice(float[] data)
  {
    getFromDevice(data, data.length, 0);
  }

  /***
   * Copies data from device to host memory.
   * 
   * @param data Array that the data will be copied to
   */
  public void getFromDevice(double[] data)
  {
    getFromDevice(data, data.length, 0);
  }

  /***
   * Gets the underlying memory object.
   * 
   * @return LWJGL memory object
   */
  public long getMemObject()
  {
    return memObject;
  }

  /** Drivers can crash if they're given memory that has been released */
  synchronized long getUsableMemObject()
  {
    if (finalized)
      throw new CyCLException("The OpenCL buffer has been freed");
    return memObject;
  }
  
  /***
   * Gets a copy of the device memory. It's updated by {@link #getFromDevice(long)}, or by calling this
   * again after copying data to or from an array.
   * 
   * @return ByteBuffer
   */
  public synchronized ByteBuffer getBuffer()
  {
    if ((buffer == null || bufferIsOld) && !finalized)
      getFromDevice(0);
    return buffer;
  }

  private synchronized void setBufferIsOld()
  {
    bufferIsOld = true;
  }
  
  /***
   * Frees all device memory associated with the buffer.
   * CyCLBuffer cannot be used anymore once this method has been executed.
   */
  public void free()
  {
    this.finalize();
  }
  
  /***
   * Frees all device memory associated with the buffer.
   * CyCLBuffer cannot be used anymore once this method has been executed.
   */
  @Override
  protected synchronized void finalize() 
  {
    if(finalized)
      return;
    finalized = true;
    clReleaseMemObject(memObject);
  }

  @Override
  public String toString() {
    return "CyCLBuffer[type="+type.toString()+",size="+elements+"]";
  }
}
