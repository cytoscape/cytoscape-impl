package org.cytoscape.cycl.internal;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.cytoscape.cycl.CyCLBuffer;
import org.cytoscape.cycl.CyCLDevice;
import org.cytoscape.cycl.CyCLException;
import org.cytoscape.cycl.CyCLKernel;
import org.cytoscape.cycl.CyCLProgram;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.lwjgl.opencl.CL10;

/** These use the fastest OpenCL device, and are skipped if there isn't one */
public class CyCLTest {
	private static final String SOURCE =
		"__kernel void Add(__global const float* a, __global float* b, float value) {\n" +
		"  int i = get_global_id(0);\n" +
		"  b[i] = a[i] + value;\n" +
		"}\n" +
		"__kernel void Reverse(__global const int* a, __global int* b, __local int* copy) {\n" +
		"  int i = get_local_id(0);\n" +
		"  copy[i] = a[get_global_id(0)];\n" +
		"  barrier(CLK_LOCAL_MEM_FENCE);\n" +
		"  b[get_global_id(0)] = copy[get_local_size(0) - 1 - i];\n" +
		"}\n";
	private static final String[] KERNELS = {"Add", "Reverse"};

	// Large enough to be copied in several parts, and not a multiple of their size
	private static final int LARGE = CyCLContextImpl.Staging.SIZE + 12345;

	private static List<CyCLDevice> devices = Collections.emptyList();
	private CyCLDevice device;

	@BeforeClass
	public static void findDevices() {
		try {
			devices = CyCLDeviceImpl.getAll("");
		} catch (LinkageError e) {
			// There isn't an OpenCL library
		}
	}

	@Before
	public void getDevice() {
		assumeTrue("There aren't any OpenCL devices", !devices.isEmpty());
		device = devices.get(0);
	}

	private CyCLKernel getKernel(String name) {
		return device.addProgram("CyCLTest", SOURCE, KERNELS, null, false).getKernel(name);
	}

	private static float[] range(int n) {
		float[] values = new float[n];
		for (int i = 0; i < n; i++) values[i] = i;
		return values;
	}

	@Test
	public void testKernels() {
		for (int n: new int[] {1, 1000, LARGE}) {
			CyCLBuffer a = device.createWriteBuffer(range(n));
			CyCLBuffer b = device.createReadBuffer(new float[n]);
			getKernel("Add").execute(new long[] {n}, null, a, b, 1.5f);
			float[] result = new float[n];
			b.getFromDevice(result);
			for (int i = 0; i < n; i++)
				assertEquals(i + 1.5f, result[i], 0f);
			a.free();
			b.free();
		}
	}

	@Test
	public void testLocalMemoryAndOffset() {
		CyCLBuffer a = device.createBuffer(new int[] {0, 1, 2, 3, 4, 5, 6, 7});
		CyCLBuffer b = device.createBuffer(new int[8]);
		CyCLKernel kernel = getKernel("Reverse");
		try {
			kernel.execute(new long[] {8}, new long[] {4}, a, b, device.createLocalSize(16));
			int[] result = new int[8];
			b.getFromDevice(result);
			assertArrayEquals(new int[] {3, 2, 1, 0, 7, 6, 5, 4}, result);

			b.setFromHost(new int[8]);
			kernel.executeWithOffset(new long[] {4}, new long[] {4}, new long[] {4}, a, b, device.createLocalSize(16));
			b.getFromDevice(result);
			assertArrayEquals(new int[] {0, 0, 0, 0, 7, 6, 5, 4}, result);
		} finally {
			a.free();
			b.free();
		}
	}

	/** All of the types can be copied more than once, in parts, and can be read as they were written */
	@Test
	public void testCopies() {
		for (int n: new int[] {0, 1, 7, LARGE}) {
			byte[] bytes = new byte[n];
			short[] shorts = new short[n];
			int[] ints = new int[n];
			long[] longs = new long[n];
			double[] doubles = new double[n];
			for (int i = 0; i < n; i++) {
				bytes[i] = (byte)i;
				shorts[i] = (short)(i * 3);
				ints[i] = i * 5;
				longs[i] = i * 5000000000L;
				doubles[i] = i / 3.0;
			}
			float[] floats = range(n);

			for (int repeat = 0; repeat < 2; repeat++) {
				CyCLBuffer buffer = repeat == 0 ? device.createBuffer(bytes) : device.createBuffer(byte.class, n);
				if (repeat == 1) buffer.setFromHost(bytes);
				byte[] newBytes = new byte[n];
				buffer.getFromDevice(newBytes);
				Arrays.fill(newBytes, (byte)0);
				buffer.getFromDevice(newBytes);
				assertArrayEquals(bytes, newBytes);
				buffer.free();

				buffer = repeat == 0 ? device.createBuffer(shorts) : device.createBuffer(short.class, n);
				if (repeat == 1) buffer.setFromHost(shorts);
				short[] newShorts = new short[n];
				buffer.getFromDevice(newShorts);
				assertArrayEquals(shorts, newShorts);
				buffer.free();

				buffer = repeat == 0 ? device.createBuffer(ints) : device.createBuffer(int.class, n);
				if (repeat == 1) buffer.setFromHost(ints);
				int[] newInts = new int[n];
				buffer.getFromDevice(newInts);
				assertArrayEquals(ints, newInts);
				buffer.free();

				buffer = repeat == 0 ? device.createBuffer(longs) : device.createBuffer(long.class, n);
				if (repeat == 1) buffer.setFromHost(longs);
				long[] newLongs = new long[n];
				buffer.getFromDevice(newLongs);
				assertArrayEquals(longs, newLongs);
				buffer.free();

				buffer = repeat == 0 ? device.createBuffer(floats) : device.createBuffer(float.class, n);
				if (repeat == 1) buffer.setFromHost(floats);
				float[] newFloats = new float[n];
				buffer.getFromDevice(newFloats);
				assertArrayEquals(floats, newFloats, 0f);
				buffer.free();

				buffer = repeat == 0 ? device.createBuffer(doubles) : device.createBuffer(double.class, n);
				if (repeat == 1) buffer.setFromHost(doubles);
				double[] newDoubles = new double[n];
				buffer.getFromDevice(newDoubles);
				assertArrayEquals(doubles, newDoubles, 0.0);
				buffer.free();
			}
		}
	}

	/** The length is in elements and the offset is in bytes */
	@Test
	public void testPartialCopies() {
		CyCLBuffer buffer = device.createBuffer(range(6));
		buffer.setFromHost(new float[] {10, 11, 12}, 2, 8);
		float[] all = new float[6];
		buffer.getFromDevice(all);
		assertArrayEquals(new float[] {0, 1, 10, 11, 4, 5}, all, 0f);

		float[] part = {-1, -1, -1};
		buffer.getFromDevice(part, 2, 12);
		assertArrayEquals(new float[] {11, 4, -1}, part, 0f);

		CyCLBuffer copy = device.createBuffer(new float[6]);
		copy.setFromDevice(buffer, 8, 8, 16);
		copy.getFromDevice(all);
		assertArrayEquals(new float[] {0, 0, 0, 0, 10, 11}, all, 0f);

		assertThrows(CyCLException.class, () -> buffer.setFromHost(new float[2], 2, 20));
		assertThrows(CyCLException.class, () -> buffer.setFromHost(new float[7]));
		assertThrows(CyCLException.class, () -> buffer.getFromDevice(new float[2], 2, -4));
		assertThrows(CyCLException.class, () -> copy.setFromDevice(buffer, 8, 20, 0));
		buffer.free();
		copy.free();
	}

	@Test
	public void testGetBuffer() {
		CyCLBuffer buffer = device.createBuffer(range(4));
		assertEquals(3f, buffer.getBuffer().getFloat(12), 0f);
		buffer.setFromHost(new float[] {5, 6, 7, 8});
		assertEquals(8f, buffer.getBuffer().getFloat(12), 0f);
		buffer.getFromDevice(8);
		assertEquals(7f, buffer.getBuffer().getFloat(0), 0f);
		buffer.free();
	}

	/** Kernels can read and write to buffers with any flags, and arrays are always copied */
	@Test
	public void testFlags() {
		for (int flags: new int[] {0, CL10.CL_MEM_READ_WRITE, CL10.CL_MEM_READ_ONLY, CL10.CL_MEM_WRITE_ONLY}) {
			for (int host: new int[] {0, CL10.CL_MEM_COPY_HOST_PTR, CL10.CL_MEM_USE_HOST_PTR, CL10.CL_MEM_ALLOC_HOST_PTR}) {
				CyCLBuffer a = device.createBuffer(range(3), flags | host);
				CyCLBuffer b = device.createBuffer(float.class, 3, flags | host);
				getKernel("Add").execute(new long[] {3}, null, a, b, 1f);
				float[] result = new float[3];
				b.getFromDevice(result);
				assertArrayEquals(new float[] {1, 2, 3}, result, 0f);
				a.free();
				b.free();
			}
		}
	}

	/** Drivers can crash if these aren't checked */
	@Test
	public void testMistakes() {
		CyCLKernel kernel = getKernel("Add");
		CyCLBuffer buffer = device.createBuffer(range(4));
		CyCLBuffer freed = device.createBuffer(range(4));
		freed.free();
		freed.free();
		assertThrows(CyCLException.class, () -> freed.getFromDevice(new float[4]));
		assertThrows(CyCLException.class, () -> kernel.execute(new long[] {4}, null, buffer, freed, 1f));
		assertThrows(CyCLException.class, () -> kernel.execute(new long[] {4}, null, buffer, null, 1f));
		assertThrows(CyCLException.class, () -> kernel.execute(new long[] {4}, null, buffer, buffer, "1"));
		assertThrows(CyCLException.class, () -> kernel.execute(new long[] {4}, null, buffer, buffer, 1.0));
		assertThrows(CyCLException.class, () -> kernel.execute(new long[] {4}, new long[] {2, 2}, buffer, buffer, 1f));
		assertThrows(CyCLException.class, () -> device.createBuffer(double.class, Integer.MAX_VALUE));

		// The device can still be used
		kernel.execute(new long[] {4}, null, buffer, buffer, 1f);
		float[] result = new float[4];
		buffer.getFromDevice(result);
		assertArrayEquals(new float[] {1, 2, 3, 4}, result, 0f);
		buffer.free();
	}

	@Test
	public void testPrograms() {
		CyCLProgram program = device.addProgram("programs", SOURCE, KERNELS, null, false);
		assertSame(program, device.addProgram("programs", SOURCE, KERNELS, null, false));
		assertSame(program, device.getProgram("programs"));
		assertNull(device.getProgram("missing"));
		assertFalse(device.hasProgram("missing"));

		StringBuilder source = new StringBuilder("__kernel void Broken() {\n");
		for (int i = 0; i < 2000; i++) source.append("unknownVariable").append(i).append(" = 1;\n");
		source.append("}");
		CyCLException e = assertThrows(CyCLException.class, 
			() -> device.addProgram("broken", source.toString(), new String[] {"Broken"}, null, true));
		assertTrue(e.getMessage(), e.getMessage().contains("unknownVariable0"));
		assertFalse(device.hasProgram("broken"));

		assertThrows(CyCLException.class, 
			() -> device.addProgram("wrong name", SOURCE, new String[] {"Missing"}, null, true));
	}

	@Test
	public void testDeviceInformation() {
		CyCLDeviceImpl impl = (CyCLDeviceImpl)device;
		assertTrue(impl.workItemDimensions >= 3 && impl.workItemDimensions < 100);
		assertEquals(impl.workItemDimensions, impl.maxWorkItemSizes.length);
		assertTrue(impl.clockFrequency >= 0 && impl.clockFrequency < 100000);
		assertTrue(device.performBenchmark(true) > 0.0);
	}

	@Test
	public void testPreferredDevice() {
		for (CyCLDevice preferred: devices)
			assertEquals(preferred.getName(), CyCLDeviceImpl.getAll(preferred.getName()).get(0).getName());
		// The fastest is used if the preferred device has been removed
		assertEquals(devices.size(), CyCLDeviceImpl.getAll("missing").size());
	}

	@Test(timeout=60000)
	public void testThreads() throws Exception {
		ExecutorService executor = Executors.newFixedThreadPool(8);
		List<Future<?>> futures = new ArrayList<>();
		for (int t = 0; t < 8; t++) {
			int n = t == 0 ? LARGE : 100 * t;
			float value = t;
			futures.add(executor.submit(() -> {
				for (int i = 0; i < 50; i++) {
					CyCLBuffer a = device.createBuffer(range(n));
					CyCLBuffer b = device.createBuffer(float.class, n);
					getKernel("Add").execute(new long[] {n}, null, a, b, value);
					float[] result = new float[n];
					b.getFromDevice(result);
					assertEquals(value, result[0], 0f);
					assertEquals(n - 1 + value, result[n - 1], 0f);
					a.free();
					b.free();
				}
			}));
		}
		executor.shutdown();
		for (Future<?> future: futures) future.get();
	}

	/** This used to use some of the thread's stack for each context */
	@Test
	public void testContexts() {
		for (int i = 0; i < 3; i++) {
			CyCLContextImpl context = (CyCLContextImpl)new CyCLFactoryImpl().createContext(device);
			assertFalse(context.isBroken());
			context.finish();
			context.finalize();
		}
	}
}
