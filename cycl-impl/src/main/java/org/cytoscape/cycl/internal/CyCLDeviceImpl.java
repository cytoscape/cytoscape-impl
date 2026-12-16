package org.cytoscape.cycl.internal;

import org.cytoscape.application.CyUserLog;
import org.cytoscape.cycl.*;

import org.lwjgl.*;
import org.lwjgl.opencl.*;
import org.lwjgl.system.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.*;

import static org.lwjgl.opencl.CL10.*;
import static org.lwjgl.system.MemoryStack.*;
import static org.lwjgl.system.MemoryUtil.*;

import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

/***
 * Represents functionality associated with a single OpenCL device.
 * All operations, e. g. memory allocation or kernel execution, should be
 * performed through the appropriate CyCLDevice object.
 * All devices present in the system are initialized as a CyCLDevice object
 * when Cytoscape starts. Manual creation should not be needed.
 *
 * @author Dimitry Tegunov
 *
 */
public class CyCLDeviceImpl implements CyCLDevice
{
  /***
   * Platform name of PoCL, a CPU-only OpenCL driver. Its embedded LLVM replaces the JVM's SIGSEGV handler
   * the first time a kernel is compiled on it. The JVM relies on that handler for ordinary
   * NullPointerExceptions, so the next one anywhere in Cytoscape crashes the whole process.
   * Listing the platform and its devices is harmless.
   */
  private static final String POCL_PLATFORM_NAME = "Portable Computing Language";

  private static final Logger logger = LoggerFactory.getLogger(CyUserLog.NAME);

  private boolean finalized;

  public String platformName;

  public final String name;
  public final String vendor;
  public final String version;
  public final DeviceTypes type;
  public final int computeUnits;
  public final long workItemDimensions;
  public final long[] maxWorkItemSizes;
  public final long maxWorkGroupSize;
  public final long clockFrequency;
  public final int addressBits;
  public final long maxMallocSize;
  public final long globalMemSize;
  public final boolean supportsECC;
  public final String localMemType;
  public final long localMemSize;
  public final long maxConstBufferSize;
  public final boolean supportsImages;
  public final int maxReadImageArgs;
  public final int maxWriteImageArgs;
  public final long[] image2DMaxSize;
  public final long[] image3DMaxSize;

  public final int prefWidthChar;
  public final int prefWidthShort;
  public final int prefWidthInt;
  public final int prefWidthLong;
  public final int prefWidthFloat;
  public final int prefWidthDouble;

  private CyCLContextImpl context;
  private final HashMap<String, CyCLProgramImpl> programs;

  private final long device;
  private final CyCLPlatformImpl devicePlatform;

  public final long bestBlockSize;
  public final long bestWarpSize;

  // Seconds, lower is better. This is infinite if the benchmark hasn't been run.
  public double benchmarkScore = Double.POSITIVE_INFINITY;

  /***
   * Initializes a context for the device and acquires all property values.
   *
   * @param device LWJGL device ID
   * @param platform LWJGL platform ID
   */
  CyCLDeviceImpl(long device, CyCLPlatform platform)
  {
    finalized = false;

    this.device = device;
    devicePlatform = (CyCLPlatformImpl)platform;

    // Obtain information about the platform the device belongs to
    platformName = devicePlatform.getPlatformInfoStringUTF8(CL10.CL_PLATFORM_NAME);
    programs = new HashMap<>();

    // Obtain information about the platform the device belongs to
    // platformName = devicePlatform.getInfoString(CL10.CL_PLATFORM_NAME);
    //if (platformName.indexOf(" ") > -1)
      //platformName = platformName.substring(0, platformName.indexOf(" "));

    // Obtain information about the device
    vendor = getDeviceInfoStringUTF8(CL_DEVICE_VENDOR);
    version = getDeviceInfoStringUTF8(CL_DEVICE_VERSION);
    name = version + " " + getDeviceInfoStringUTF8(CL_DEVICE_NAME);

    // Device type can be in theory a combination of multiple enum values, GPU is probably the most important indicator
    long longType = getDeviceInfoLong(CL10.CL_DEVICE_TYPE);
    if((longType & CL10.CL_DEVICE_TYPE_GPU) != 0)
      type = DeviceTypes.GPU;
    else if((longType & CL10.CL_DEVICE_TYPE_ACCELERATOR) != 0)
      type = DeviceTypes.Accelerator;
    else //if((longType & CL10.CL_DEVICE_TYPE_CPU) != 0)
      type = DeviceTypes.CPU;

    computeUnits = getDeviceInfoInt(CL10.CL_DEVICE_MAX_COMPUTE_UNITS);
    workItemDimensions = getDeviceInfoInt(CL10.CL_DEVICE_MAX_WORK_ITEM_DIMENSIONS);
    maxWorkItemSizes = getDeviceInfoLongArray(CL10.CL_DEVICE_MAX_WORK_ITEM_SIZES);
    maxWorkGroupSize = getDeviceInfoLong(CL10.CL_DEVICE_MAX_WORK_GROUP_SIZE);
    clockFrequency = getDeviceInfoInt(CL10.CL_DEVICE_MAX_CLOCK_FREQUENCY);
    addressBits = getDeviceInfoInt(CL10.CL_DEVICE_ADDRESS_BITS);
    maxMallocSize = getDeviceInfoLong(CL10.CL_DEVICE_MAX_MEM_ALLOC_SIZE);
    globalMemSize = getDeviceInfoLong(CL10.CL_DEVICE_GLOBAL_MEM_SIZE);
    supportsECC = getDeviceInfoInt(CL10.CL_DEVICE_ERROR_CORRECTION_SUPPORT) > 0;
    localMemType = getDeviceInfoInt(CL10.CL_DEVICE_LOCAL_MEM_TYPE) == 1 ? "local" : "global";
    localMemSize = getDeviceInfoLong(CL10.CL_DEVICE_LOCAL_MEM_SIZE);
    maxConstBufferSize = getDeviceInfoLong(CL10.CL_DEVICE_MAX_CONSTANT_BUFFER_SIZE);
    supportsImages = getDeviceInfoInt(CL10.CL_DEVICE_IMAGE_SUPPORT) > 0;
    maxReadImageArgs = getDeviceInfoInt(CL10.CL_DEVICE_MAX_READ_IMAGE_ARGS);
    maxWriteImageArgs = getDeviceInfoInt(CL10.CL_DEVICE_MAX_WRITE_IMAGE_ARGS);
    image2DMaxSize = new long[] { getDeviceInfoLong(CL10.CL_DEVICE_IMAGE2D_MAX_WIDTH),
                    getDeviceInfoLong(CL10.CL_DEVICE_IMAGE2D_MAX_HEIGHT) };
    image3DMaxSize = new long[] { getDeviceInfoLong(CL10.CL_DEVICE_IMAGE3D_MAX_WIDTH),
                    getDeviceInfoLong(CL10.CL_DEVICE_IMAGE3D_MAX_HEIGHT),
                    getDeviceInfoLong(CL10.CL_DEVICE_IMAGE3D_MAX_DEPTH) };

    prefWidthChar = getDeviceInfoInt(CL10.CL_DEVICE_PREFERRED_VECTOR_WIDTH_CHAR);
    prefWidthShort = getDeviceInfoInt(CL10.CL_DEVICE_PREFERRED_VECTOR_WIDTH_SHORT);
    prefWidthInt = getDeviceInfoInt(CL10.CL_DEVICE_PREFERRED_VECTOR_WIDTH_INT);
    prefWidthLong = getDeviceInfoInt(CL10.CL_DEVICE_PREFERRED_VECTOR_WIDTH_LONG);
    prefWidthFloat = getDeviceInfoInt(CL10.CL_DEVICE_PREFERRED_VECTOR_WIDTH_FLOAT);
    prefWidthDouble = getDeviceInfoInt(CL10.CL_DEVICE_PREFERRED_VECTOR_WIDTH_DOUBLE);

    // Nvidia and Intel have 32 threads per warp, AMD has 64
    if(type == DeviceTypes.GPU)
      {
        if(platformName.toLowerCase().contains("amd"))
        {
          bestBlockSize = 128;
          bestWarpSize = 64;
        }
        else if(platformName.toLowerCase().contains("nvidia"))
        {
          bestBlockSize = 192;
          bestWarpSize = 32;
        }
        else if(platformName.toLowerCase().contains("intel"))
        {
          bestBlockSize = 128;
          bestWarpSize = 32;
        }
        else if(platformName.toLowerCase().contains("apple"))   // These guys are special.
        {
          String lowName = name.toLowerCase();

          if(lowName.contains("radeon") || lowName.contains("fire"))
          {
            bestBlockSize = 128;
            bestWarpSize = 64;
          }
          else if(lowName.contains("geforce") ||
                  lowName.contains("gtx") ||
                  lowName.contains("quadro") ||
                  lowName.contains("tesla"))
          {
            bestBlockSize = 192;
            bestWarpSize = 32;
          }
          else    // Probably Intel.
          {
            bestBlockSize = 128;
            bestWarpSize = 32;
          }
        }
        else  // A new player has entered the GPU market!
        {
          bestBlockSize = 32;
          bestWarpSize = 32;
        }
      }
    else  // CPU
    {
      bestBlockSize = 1;
      bestWarpSize = 1;
    }


    // This is last so that it doesn't need to be released if there's a problem with any of the above
    context = new CyCLContextImpl(platform, this);
  }

  /** Whether OpenCL 1.2's clGetKernelArgInfo can be used. The version always starts with "OpenCL major.minor". */
  boolean supportsKernelArgInfo()
  {
    return devicePlatform.getCapabilities().OpenCL12
           && !version.startsWith("OpenCL 1.0") && !version.startsWith("OpenCL 1.1");
  }

  /**
   * Some errors, such as a kernel using memory outside of its buffers, mean that nothing else can be run in the same
   * context. One broken kernel shouldn't stop everything else from using the device until Cytoscape is restarted, so
   * this starts again with a new context. The programs need to be added again, and existing buffers can't be used.
   * Not all drivers allow it: NVIDIA's doesn't let the same process use OpenCL again after some errors.
   */
  private CyCLContextImpl getContext()
  {
    synchronized (programs)
    {
      if (context.isBroken())
      {
        logger.warn("Restarting OpenCL for " + name + " because of an earlier error");
        programs.clear();
        try
        {
          context = new CyCLContextImpl(devicePlatform, this);
        }
        catch (RuntimeException e)
        {
          throw new CyCLException("OpenCL stopped working because of an earlier error. Cytoscape needs to be restarted to use "+name+" again.", e);
        }
      }
      return context;
    }
  }

  /**
   * Runs a simple benchmark on the device. If there is a problem, a {@link CyCLException} is thrown, otherwise
   * it returns the benchmark score.
   * @param useOffsets if true, the benchmark includes offset workloads
   * @return the time in seconds. The lower, the better.
   */
  public double performBenchmark(boolean useOffsets)
  {
    final int n = 1 << 11; // The time goes up with the square of this
    final int repeats = 3;

    int[] a = new int[n];
    for(int i = 0; i < n; i++)
      a[i] = i;
    int[] c = new int[n];

    CyCLProgramImpl program = null;
    List<CyCLBuffer> buffers = new ArrayList<>();
    try
    {
      program = new CyCLProgramImpl(getContext(), this, getClass().getResource("/Benchmark.cl"), new String[] { "BenchmarkKernel" }, null, false);
      CyCLKernel kernel = program.getKernel("BenchmarkKernel");

      buffers.add(createWriteBuffer(a));
      buffers.add(createWriteBuffer(a));
      buffers.add(createReadBuffer(c));

      // The first one is a warm up
      double best = Double.POSITIVE_INFINITY;
      for (int repeat = 0; repeat <= repeats; repeat++)
      {
        long timeStart = System.nanoTime();
        if (useOffsets)
        {
          for (int offset = 0; offset < n; offset += 1024)
            kernel.executeWithOffset(new long[] { 1024 }, null, new long[] { offset }, buffers.get(0), buffers.get(1), buffers.get(2), n);
        }
        else
          kernel.execute(new long[] { n }, null, buffers.get(0), buffers.get(1), buffers.get(2), n);

        if (repeat > 0)
          best = Math.min(best, (System.nanoTime() - timeStart) * 1e-9);
      }

      // Get back the result to check its correctness
      buffers.get(2).getFromDevice(c);
      for (int i = 0; i < n; i++)
      {
        if (c[i] != Math.max(0, i - 1))
          throw new CyCLException("OpenCL benchmark produced wrong value for "+i+".  Expected "+Math.max(0,i-1)+" but got "+c[i]);
      }

      return best;
    }
    catch (IOException e)
    {
      throw new CyCLException("Could not read the benchmark program.", e);
    }
    finally
    {
      for (CyCLBuffer buffer : buffers)
        buffer.free();
      if (program != null)
        program.finalize();
    }
  }

  /***
   * Gets the underlying LWJGL device ID.
   *
   * @return LWJGL device ID
   */
    public long getDevice()
    {
      return device;
    }

    /***
     * Gets the underlying LWJGL platform ID.
     *
     * @return LWJGL platform ID
     */
    public CyCLPlatform getPlatform()
    {
      return devicePlatform;
    }

    /***
     * Return the maximum work group size for this device
     *
     * @return maximum work group size
     */
    public long getMaxWorkGroupSize()
    {
      return maxWorkGroupSize;
    }

    /***
     * Return the best block size for this device
     *
     * @return Optimal block size for this architecture
     */
    public long getBestBlockSize()
    {
      return bestBlockSize;
    }

    /***
     * Return the best warp size for this device
     *
     * @return Best warp size for this architecture
     */
    public long getBestWarpSize()
    {
      return bestWarpSize;
    }

    /***
     * Suggests an optimal block (work item) size for the given global item count.
     *
     * @param n Global item count
     * @return Optimal block size for this architecture
     */
    public long getBestBlockSize(long n)
    {
      return Math.min(bestBlockSize, (n + bestWarpSize - 1) / bestWarpSize * bestWarpSize);
    }

    /***
     * Determines if a program with the given name has already been compiled and stored.
     *
     * @param name Program name
     * @return True if the program has been compiled, false otherwise
     */
    public Boolean hasProgram(String name)
    {
      synchronized (programs)
      {
        getContext(); // This removes them if they can't be used any more
        return programs.containsKey(name);
      }
    }

    /***
     * Attempts to find a pre-compiled program with the given name.
     *
     * @param name Program name
     * @return The program if it is found, null otherwise
     */
    public CyCLProgram getProgram(String name)
    {
      synchronized (programs)
      {
        getContext(); // This removes them if they can't be used any more
        return programs.get(name);
      }
    }

    /***
     * Compiles a program and its kernels, and stores it for further use.
     *
     * @param name Program name
     * @param programSources Strings containing the individual files comprising the program
     * @param kernelNames An array of kernel names, as used in the program
     * @param defines Dictionary of definitions to be injected as "#define key value"; can be null
     * @return The program if it has been successfully compiled
     */
    public CyCLProgram addProgram(String name, String[] programSources, String[] kernelNames, HashMap<String, String> defines, boolean silentCompilation)
    {
      // Locked while it's being built, so that two threads can't both build it
      synchronized (programs)
      {
        CyCLProgramImpl program = (CyCLProgramImpl)getProgram(name);
        if (program == null)
        {
          program = new CyCLProgramImpl(getContext(), this, programSources, kernelNames, getAllDefines(defines), silentCompilation);
          programs.put(name, program);
        }
        return program;
      }
    }

    private HashMap<String, String> getAllDefines(HashMap<String, String> defines)
    {
      HashMap<String, String> allDefines = getDeviceSpecificDefines();
      if (defines != null)
        allDefines.putAll(defines);
      return allDefines;
    }

    /***
     * Compiles a program and its kernels, and stores it for further use.
     *
     * @param name Program name
     * @param programSource A sring containing the program source
     * @param kernelNames An array of kernel names, as used in the program
     * @param defines Dictionary of definitions to be injected as "#define key value"; can be null
     * @return The program if it has been successfully compiled
     */
    public CyCLProgram addProgram(String name, String programSource, String[] kernelNames, HashMap<String, String> defines, boolean silentCompilation)
    {
      return addProgram(name, new String[] {programSource}, kernelNames, defines, silentCompilation);
    }

    /***
     * Compiles a program and its kernels, and stores it for further use.
     *
     * @param name Program name
     * @param resourcePath Path to the resource with the program's text
     * @param kernelNames An array of kernel names, as used in the program
     * @param defines Dictionary of definitions to be injected as "#define key value"; can be null
     * @return The program if it has been successfully compiled
     */
    public CyCLProgram addProgram(String name, URL resourcePath, String[] kernelNames, HashMap<String, String> defines, boolean silentCompilation)
    {
      CyCLProgram program = getProgram(name);
      return program != null ? program : addProgram(name, readProgram(resourcePath), kernelNames, defines, silentCompilation);
    }

    private static String readProgram(URL resourcePath)
    {
      try
      {
        return CyCLProgramImpl.read(resourcePath);
      }
      catch (IOException e)
      {
        throw new CyCLException("Error reading OpenCL program.", e);
      }
    }

    /***
     * Compiles a program and its kernels, and stores it, possibly replacing (and destroying) an old instance.
     *
     * @param name Program name
     * @param resourcePath Path to the resource with the program's text
     * @param kernelNames An array of kernel names, as used in the program
     * @param defines Dictionary of definitions to be injected as "#define key value"; can be null
     * @return The program if it has been successfully compiled
     */
    public CyCLProgram forceAddProgram(String name, URL resourcePath, String[] kernelNames, HashMap<String, String> defines, boolean silentCompilation)
    {
      String source = readProgram(resourcePath);
      synchronized (programs)
      {
        // The old one is kept if there's a problem with the new one
        CyCLProgramImpl added = new CyCLProgramImpl(getContext(), this, source, kernelNames, getAllDefines(defines), silentCompilation);
        CyCLProgramImpl old = programs.put(name, added);
        if (old != null)
          old.finalize();
        return added;
      }
    }

    /***
     * Gets a dictionary of device-specific values that will be defined in the compiled program
     *
     * @return Dictionary of key-value pairs, as in "#define key value"
     */
    public HashMap<String, String> getDeviceSpecificDefines()
    {
      HashMap<String, String> defines = new HashMap<>();
      if (this.type == DeviceTypes.GPU)
        defines.put("CYCL_GPU", "");
      else
        defines.put("CYCL_CPU", "");
      defines.put("CYCL_WARP", String.valueOf(this.bestWarpSize));

      return defines;
    }

    /***
     * Pauses the calling thread until all items in the device's command queue have been finished.
     */
    public void finishQueue()
    {
      getContext().finish();
    }

    /***
     * Allocates memory on this device without filling it with any data.
     * Kernels can both read it and write to it.
     * @param type Buffer element type
     * @param elements Number of elements
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createBuffer(Class<?> type, int elements)
    {
      return new CyCLBufferImpl(getContext(), type, elements);
    }

    /***
     * Allocates memory on this device without filling it with any data.
     * @param type Buffer element type
     * @param elements Number of elements
     * @param bits the CL_MEM bits that describe the buffer type
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createBuffer(Class<?> type, int elements, int bits)
    {
      return new CyCLBufferImpl(getContext(), type, elements, bits);
    }

    /***
     * Allocate a buffer that will be sent to the device and fills
     * it with host data.
     * @param data Byte array with data to be copied
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createWriteBuffer(byte[] data) {
      return createBuffer(data, CL10.CL_MEM_READ_WRITE | CL10.CL_MEM_COPY_HOST_PTR);
    }

    /***
     * Allocate a buffer that will be read from the device.
     * @param data Byte array the data will be copied into
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createReadBuffer(byte[] data) {
      return createBuffer(byte.class, data.length);
    }

    /***
     * Allocate a buffer that will be both read and written to/from the device.
     * @param data Byte array the data will be filled with and copied into
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createBuffer(byte[] data) {
      return createBuffer(data, CL10.CL_MEM_READ_WRITE | CL10.CL_MEM_COPY_HOST_PTR);
    }

    /***
     * Allocates memory on this device and fills it with host data.
     * @param data Byte array with data to be copied
     * @param bits the CL_MEM bits that describe the buffer type
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createBuffer(byte[] data, int bits)
    {
      return new CyCLBufferImpl(getContext(), data, bits);
    }

    /***
     * Allocate a buffer that will be sent to the device and fills
     * it with host data.
     * @param data Int16 array with data to be copied
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createWriteBuffer(short[] data) {
      return createBuffer(data, CL10.CL_MEM_READ_WRITE | CL10.CL_MEM_COPY_HOST_PTR);
    }

    /***
     * Allocate a buffer that will be read from the device.
     * @param data Int16 array the data will be copied into
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createReadBuffer(short[] data) {
      return createBuffer(short.class, data.length);
    }

    /***
     * Allocate a buffer that will be both read and written to/from the device.
     * @param data Int16 array the data will be filled with and copied into
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createBuffer(short[] data) {
      return createBuffer(data, CL10.CL_MEM_READ_WRITE | CL10.CL_MEM_COPY_HOST_PTR);
    }

    /***
     * Allocates memory on this device and fills it with host data.
     * @param data Int16 array with data to be copied
     * @param bits the CL_MEM bits that describe the buffer type
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createBuffer(short[] data, int bits)
    {
      return new CyCLBufferImpl(getContext(), data, bits);
    }

    /***
     * Allocate a buffer that will be sent to the device and fills
     * it with host data.
     * @param data Int32 array with data to be copied
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createWriteBuffer(int[] data) {
      return createBuffer(data, CL10.CL_MEM_READ_WRITE | CL10.CL_MEM_COPY_HOST_PTR);
    }

    /***
     * Allocate a buffer that will be read from the device.
     * @param data Int32 array the data will be copied into
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createReadBuffer(int[] data) {
      return createBuffer(int.class, data.length);
    }

    /***
     * Allocate a buffer that will be both read and written to/from the device.
     * @param data Int32 array the data will be filled with and copied into
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createBuffer(int[] data) {
      return createBuffer(data, CL10.CL_MEM_READ_WRITE | CL10.CL_MEM_COPY_HOST_PTR);
    }
    /***
     * Allocates memory on this device and fills it with host data.
     * @param data Int32 array with data to be copied
     * @param bits the CL_MEM bits that describe the buffer type
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createBuffer(int[] data, int bits)
    {
      return new CyCLBufferImpl(getContext(), data, bits);
    }

    /***
     * Allocate a buffer that will be sent to the device and fills
     * it with host data.
     * @param data Int64 array with data to be copied
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createWriteBuffer(long[] data) {
      return createBuffer(data, CL10.CL_MEM_READ_WRITE | CL10.CL_MEM_COPY_HOST_PTR);
    }

    /***
     * Allocate a buffer that will be read from the device.
     * @param data Int64 array the data will be copied into
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createReadBuffer(long[] data) {
      return createBuffer(long.class, data.length);
    }

    /***
     * Allocate a buffer that will be both read and written to/from the device.
     * @param data Int64 array the data will be filled with and copied into
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createBuffer(long[] data) {
      return createBuffer(data, CL10.CL_MEM_READ_WRITE | CL10.CL_MEM_COPY_HOST_PTR);
    }

    /***
     * Allocates memory on this device and fills it with host data.
     * @param data Int64 array with data to be copied
     * @param bits the CL_MEM bits that describe the buffer type
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createBuffer(long[] data, int bits)
    {
      return new CyCLBufferImpl(getContext(), data, bits);
    }

    /***
     * Allocate a buffer that will be sent to the device and fills
     * it with host data.
     * @param data Float32 array with data to be copied
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createWriteBuffer(float[] data) {
      return createBuffer(data, CL10.CL_MEM_READ_WRITE | CL10.CL_MEM_COPY_HOST_PTR);
    }

    /***
     * Allocate a buffer that will be read from the device.
     * @param data Float32 array the data will be copied into
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createReadBuffer(float[] data) {
      return createBuffer(float.class, data.length);
    }

    /***
     * Allocate a buffer that will be both read and written to/from the device.
     * @param data Float32 array the data will be filled with and copied into
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createBuffer(float[] data) {
      return createBuffer(data, CL10.CL_MEM_READ_WRITE | CL10.CL_MEM_COPY_HOST_PTR);
    }

    /***
     * Allocates memory on this device and fills it with host data.
     * @param data Float32 array with data to be copied
     * @param bits the CL_MEM bits that describe the buffer type
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createBuffer(float[] data, int bits)
    {
      return new CyCLBufferImpl(getContext(), data, bits);
    }

    /***
     * Allocate a buffer that will be sent to the device and fills
     * it with host data.
     * @param data Float64 array with data to be copied
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createWriteBuffer(double[] data) {
      return createBuffer(data, CL10.CL_MEM_READ_WRITE | CL10.CL_MEM_COPY_HOST_PTR);
    }

    /***
     * Allocate a buffer that will be read from the device.
     * @param data Float64 array the data will be copied into
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createReadBuffer(double[] data) {
      return createBuffer(double.class, data.length);
    }

    /***
     * Allocate a buffer that will be both read and written to/from the device.
     * @param data Float64 array the data will be filled with and copied into
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createBuffer(double[] data) {
      return createBuffer(data, CL10.CL_MEM_READ_WRITE | CL10.CL_MEM_COPY_HOST_PTR);
    }

    /***
     * Allocates memory on this device and fills it with host data.
     * @param data Float64 array with data to be copied
     * @param bits the CL_MEM bits that describe the buffer type
     * @return CyCLBuffer object with a pointer to the allocated memory
     */
    public CyCLBuffer createBuffer(double[] data, int bits)
    {
      return new CyCLBufferImpl(getContext(), data, bits);
    }

  @Override
  public CyCLLocalSize createLocalSize(long size) {
    return new CyCLLocalSizeImpl(size);
  }


  /*
   * Various device information strings
   */
  public String getName() {
    return name;
  }

  public String getVendor() {
    return vendor;
  }

  public String getVersion() {
    return version;
  }

  public DeviceTypes getType() {
    return type;
  }

    /***
     * Releases all native resources associated with the device.
     * Object cannot be used anymore once this method has been called.
     */
  @Override
  protected void finalize()
  {
    if (finalized)
      return;
    finalized = true;

    // This is also used if the constructor failed
    if (programs != null)
      for (CyCLProgramImpl program : programs.values())
        program.finalize();
    if (context != null)
      context.finalize();
  }

  /***
   * cytoscape.sh preloads the JDK's libjsig on Linux, which keeps the JVM's signal handlers in place whatever
   * a driver does. Other ways of starting Cytoscape, such as the installer's launcher, don't.
   */
  private static boolean isSignalChainingEnabled()
  {
    String preload = System.getenv("LD_PRELOAD");
    return preload != null && preload.contains("libjsig");
  }

  /***
   * Initializes all devices present in the system and returns them as a list, with the preferred one first.
   * If there isn't one, or it isn't available any more, the fastest is first. Devices that don't work are left out.
   *
   * @param preferredDevice the name of the preferred device, which can be empty
   * @return List of all initialized devices
   */
  public static List<CyCLDevice> getAll(final String preferredDevice)
  {
    List<CyCLDeviceImpl> devices = new ArrayList<>();
    for (CyCLPlatform platform : CyCLPlatformImpl.getPlatforms())
    {
      if (POCL_PLATFORM_NAME.equals(platform.getName()) && !isSignalChainingEnabled())
      {
        logger.info("Skipping OpenCL platform "+platform.getName()+": it can crash Java unless libjsig is preloaded");
        continue;
      }

      try
      {
        long[] ids = platform.getDevices(CL10.CL_DEVICE_TYPE_ALL);
        if (ids == null)
          continue; // No devices for this platform

        for (long id : ids)
        {
          try
          {
            devices.add(new CyCLDeviceImpl(id, platform));
          }
          catch (RuntimeException e)
          {
            // We may have a device that is mis-behaving, but we should still keep on trying
            logger.warn("Skipping an OpenCL device from "+platform.getName()+" that isn't working", e);
          }
        }
      }
      catch (RuntimeException e)
      {
        // Some drivers do this if they don't support any of the hardware
        logger.info("Skipping OpenCL platform "+platform.getName()+": "+e.getMessage());
      }
    }

    for (CyCLDeviceImpl device : devices)
    {
      if (device.getName().equals(preferredDevice))
      {
        devices.remove(device);
        devices.add(0, device);
        return new ArrayList<>(devices);
      }
    }

    // Even if there's only one, this checks that it works
    devices.removeIf(device -> {
      try
      {
        device.benchmarkScore = device.performBenchmark(false);
        logger.debug("OpenCL benchmark for "+device.getName()+": "+device.benchmarkScore+" seconds");
        return false;
      }
      catch (RuntimeException e)
      {
        logger.warn("Skipping OpenCL device "+device.getName()+" because it isn't working", e);
        device.finalize();
        return true;
      }
    });
    devices.sort(Comparator.comparingDouble(device -> device.benchmarkScore));

    return new ArrayList<>(devices);
  }

    int getDeviceInfoInt(int param_name) {
        try (MemoryStack stack = stackPush()) {
            IntBuffer pl = stack.mallocInt(1);
            CyCLUtils.checkCLError(clGetDeviceInfo(this.device, param_name, pl, null));
            return pl.get(0);
        }
    }

    long getDeviceInfoLong(int param_name) {
        try (MemoryStack stack = stackPush()) {
            LongBuffer pl = stack.mallocLong(1);
            CyCLUtils.checkCLError(clGetDeviceInfo(this.device, param_name, pl, null));
            return pl.get(0);
        }
    }

    long getDeviceInfoPointer(int param_name) {
        try (MemoryStack stack = stackPush()) {
            PointerBuffer pp = stack.mallocPointer(1);
            CyCLUtils.checkCLError(clGetDeviceInfo(this.device, param_name, pp, null));
            return pp.get(0);
        }
    }

    long[] getDeviceInfoLongArray(int param_name) {
        try (MemoryStack stack = stackPush()) {
            PointerBuffer pp = stack.mallocPointer(1);
            CyCLUtils.checkCLError(clGetDeviceInfo(this.device, param_name, (ByteBuffer)null, pp));

            int size = (int)pp.get(0);

            LongBuffer buffer = stack.mallocLong(size / Long.BYTES);
            CyCLUtils.checkCLError(clGetDeviceInfo(this.device, param_name, buffer, null));
            long[] ret = new long[buffer.remaining()];
            buffer.get(ret);
            return ret;
        }
    }

    String getDeviceInfoStringUTF8(int param_name) {
        try (MemoryStack stack = stackPush()) {
            PointerBuffer pp = stack.mallocPointer(1);
            CyCLUtils.checkCLError(clGetDeviceInfo(this.device, param_name, (ByteBuffer)null, pp));
            int bytes = (int)pp.get(0);

            ByteBuffer buffer = stack.malloc(bytes);
            CyCLUtils.checkCLError(clGetDeviceInfo(this.device, param_name, buffer, null));

            return memUTF8(buffer, bytes - 1);
        }
    }
}
