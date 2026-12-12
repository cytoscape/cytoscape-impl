package org.cytoscape.edge.bundler.internal;


/*
 * #%L
 * Cytoscape Edge Bundler Impl (edge-bundler-impl)
 * %%
 * Copyright (C) 2006 - 2026 The Cytoscape Consortium
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as
 * published by the Free Software Foundation, either version 2.1 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Lesser Public License for more details.
 *
 * You should have received a copy of the GNU General Lesser Public
 * License along with this program.  If not, see
 * <http://www.gnu.org/licenses/lgpl-2.1.html>.
 * #L%
 */

import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_X_LOCATION;
import static org.cytoscape.view.presentation.property.BasicVisualLexicon.NODE_Y_LOCATION;

import java.util.List;

import org.cytoscape.application.CyUserLog;
import org.cytoscape.cycl.CyCLDevice;
import org.cytoscape.cycl.CyCLFactory;
import org.cytoscape.edge.bundler.internal.kde.JavaKdeBackend;
import org.cytoscape.edge.bundler.internal.kde.KdeBackend;
import org.cytoscape.edge.bundler.internal.kde.KdeBundler;
import org.cytoscape.edge.bundler.internal.kde.KdeParams;
import org.cytoscape.edge.bundler.internal.kde.OpenCLKdeBackend;
import org.cytoscape.edge.bundler.internal.kde.PolylineOps;
import org.cytoscape.model.CyEdge;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.task.AbstractNetworkViewTask;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.model.View;
import org.cytoscape.work.TaskMonitor;
import org.cytoscape.work.Tunable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fast edge bundling by kernel density estimation (see {@link KdeBundler}),
 * on the best OpenCL device when one is available and in multi-threaded Java
 * otherwise. The bundled shapes are stored as edge bends.
 */
public class KdeEdgeBundlerTask extends AbstractNetworkViewTask {

	private static final Logger logger = LoggerFactory.getLogger(CyUserLog.NAME);
	private static final String ADVANCED = "Advanced";

	@Tunable(description = "Number of handles per edge:", gravity = 1.0,
			tooltip = "Bend handles stored per edge (2-50). More handles follow the bundles more closely.")
	public int numHandles = 8;

	@Tunable(description = "Iterations:", gravity = 2.0)
	public int iterations = 12;

	@Tunable(description = "Initial kernel bandwidth (fraction of network size):", gravity = 3.0,
			tooltip = "Larger values merge edges into fewer, wider bundles.")
	public double bandwidth = 0.06;

	@Tunable(description = "Bandwidth decay per iteration:", gravity = 4.0)
	public double bandwidthDecay = 0.8;

	@Tunable(description = "Attraction step (fraction of bandwidth):", gravity = 5.0)
	public double attraction = 0.5;

	@Tunable(description = "Smoothing (0-1):", gravity = 6.0)
	public double smoothing = 0.5;

	@Tunable(description = "Relaxation (0 = tight bundles, 1 = straight edges):", gravity = 7.0)
	public double relaxation = 0.1;

	@Tunable(description = "Use OpenCL (GPU) when available", gravity = 8.0)
	public boolean useOpenCL = true;

	@Tunable(description = "Samples per edge:", groups = ADVANCED, params = "displayState=collapsed", gravity = 9.0)
	public int samplesPerEdge = 32;

	@Tunable(description = "Density grid resolution:", groups = ADVANCED, params = "displayState=collapsed", gravity = 10.0)
	public int gridResolution = 512;

	private final int selection;
	private final CyServiceRegistrar serviceRegistrar;

	KdeEdgeBundlerTask(CyNetworkView view, int selection, CyServiceRegistrar serviceRegistrar) {
		super(view);
		this.selection = selection;
		this.serviceRegistrar = serviceRegistrar;
	}

	KdeParams params() {
		final KdeParams p = new KdeParams();
		p.iterations = iterations;
		p.bandwidth = bandwidth;
		p.bandwidthDecay = bandwidthDecay;
		p.attraction = attraction;
		p.smoothing = smoothing;
		p.relaxation = relaxation;
		p.samplesPerEdge = samplesPerEdge;
		p.gridResolution = gridResolution;
		return p.validate();
	}

	@Override
	public void run(TaskMonitor tm) {
		tm.setTitle("Fast Edge Bundling");
		numHandles = Math.max(1, Math.min(50, numHandles));
		final KdeParams p = params();

		tm.setStatusMessage("Collecting edges...");
		final List<View<CyEdge>> edges = EdgeSelection.select(view, selection);
		final int E = edges.size();
		if (E < 2) {
			logger.warn("Edge bundling needs at least two edges between distinct nodes.");
			return;
		}

		final double[] sx = new double[E], sy = new double[E], tx = new double[E], ty = new double[E];
		for (int e = 0; e < E; e++) {
			final CyEdge edge = edges.get(e).getModel();
			final View<?> s = view.getNodeView(edge.getSource());
			final View<?> t = view.getNodeView(edge.getTarget());
			sx[e] = s.getVisualProperty(NODE_X_LOCATION);
			sy[e] = s.getVisualProperty(NODE_Y_LOCATION);
			tx[e] = t.getVisualProperty(NODE_X_LOCATION);
			ty[e] = t.getVisualProperty(NODE_Y_LOCATION);
		}

		float[] pts = null;
		final long t0 = System.nanoTime();
		String backendName = null;

		final KdeBackend gpu = useOpenCL ? openCLBackend() : null;
		if (gpu != null) {
			try {
				tm.setStatusMessage("Bundling " + E + " edges on " + gpu.getName() + "...");
				pts = PolylineOps.straight(sx, sy, tx, ty, p.samplesPerEdge);
				KdeBundler.bundle(pts, E, p, gpu, tm::setProgress, () -> cancelled);
				backendName = gpu.getName();
			} catch (Throwable ex) {
				logger.warn("OpenCL edge bundling failed (" + ex + "); falling back to the CPU.");
				pts = null;
			} finally {
				gpu.close();
			}
		}

		if (pts == null) {
			final KdeBackend cpu = new JavaKdeBackend();
			try {
				tm.setStatusMessage("Bundling " + E + " edges on " + cpu.getName() + "...");
				pts = PolylineOps.straight(sx, sy, tx, ty, p.samplesPerEdge);
				KdeBundler.bundle(pts, E, p, cpu, tm::setProgress, () -> cancelled);
				backendName = cpu.getName();
			} finally {
				cpu.close();
			}
		}

		if (cancelled) {
			logger.info("Edge bundling cancelled.");
			return;
		}

		logger.info(String.format("Bundled %d edges with %s in %.1f ms.", E, backendName,
				(System.nanoTime() - t0) / 1e6));

		tm.setStatusMessage("Creating edge bends...");
		BendWriter.write(view, edges, pts, p.samplesPerEdge, numHandles, serviceRegistrar);
		view.updateView();

		final String warning = BendVisibility.warning(view, E, serviceRegistrar);
		if (warning != null) {
			logger.warn(warning);
			tm.showMessage(TaskMonitor.Level.WARN, warning);
		}
	}

	/** The best OpenCL device's backend, or null if OpenCL isn't available. */
	private KdeBackend openCLBackend() {
		try {
			final CyCLFactory cycl = serviceRegistrar.getService(CyCLFactory.class);
			if (cycl == null || !cycl.isInitialized())
				return null;
			final CyCLDevice device = cycl.getDevice();
			if (device == null)
				return null;
			return new OpenCLKdeBackend(device);
		} catch (Throwable ex) {
			// No CyCL service, no device, or the kernels did not compile.
			logger.info("OpenCL not available for edge bundling: " + ex.getMessage());
			return null;
		}
	}
}
