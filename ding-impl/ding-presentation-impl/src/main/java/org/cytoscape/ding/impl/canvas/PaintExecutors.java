package org.cytoscape.ding.impl.canvas;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Thread pools shared by all network views for painting parts of a frame in parallel.
 * <br>
 * Tasks on {@link #LAYERS} may wait for tasks on {@link #EDGE_SLICES}, tasks on EDGE_SLICES never wait for
 * anything. Keeping them in separate pools means a layer task waiting for its slices can't take the thread the
 * slices need, so the pools can't deadlock however many views paint at once.
 */
public final class PaintExecutors {

	private static final int CORES = Math.max(1, Runtime.getRuntime().availableProcessors());
	
	/** Paints whole layers (the edge layer) concurrently with the frame thread. */
	public static final ExecutorService LAYERS = create("ding-layer-painter", CORES);
	
	/** Paints slices of the edge layer. */
	public static final ExecutorService EDGE_SLICES = create("ding-edge-slice-painter", CORES);
	
	/**
	 * Most buffers the edge layer is split into, 1 turns splitting off. Set with -Dding.edgeSlices.
	 * The default leaves a core for the frame thread, which paints nodes at the same time.
	 * Fewer are used when the edges are cheap to draw compared to the size of the buffers.
	 */
	public static final int EDGE_SLICE_COUNT = Math.max(1, Integer.getInteger("ding.edgeSlices", Math.min(4, CORES - 1)));
	
	private PaintExecutors() { }
	
	private static ExecutorService create(String name, int threads) {
		var count = new AtomicInteger();
		var executor = new ThreadPoolExecutor(threads, threads, 30, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), r -> {
			var thread = new Thread(r, name + "-" + count.incrementAndGet());
			thread.setDaemon(true);
			return thread;
		});
		executor.allowCoreThreadTimeOut(true);
		return executor;
	}
}
