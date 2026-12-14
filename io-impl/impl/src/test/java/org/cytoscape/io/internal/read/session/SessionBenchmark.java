package org.cytoscape.io.internal.read.session;

import static org.junit.Assume.assumeTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import java.awt.Color;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.cytoscape.application.CyApplicationManager;
import org.cytoscape.application.NetworkViewRenderer;
import org.cytoscape.ding.DVisualLexicon;
import org.cytoscape.equations.EquationCompiler;
import org.cytoscape.event.CyEvent;
import org.cytoscape.event.CyEventHelper;
import org.cytoscape.event.CyPayloadEvent;
import org.cytoscape.group.CyGroupFactory;
import org.cytoscape.group.CyGroupManager;
import org.cytoscape.io.DataCategory;
import org.cytoscape.io.internal.read.CyNetworkReaderManagerImpl;
import org.cytoscape.io.internal.read.CyPropertyReaderManagerImpl;
import org.cytoscape.io.internal.read.VizmapReaderManagerImpl;
import org.cytoscape.io.internal.read.datatable.CSVCyReaderFactory;
import org.cytoscape.io.internal.read.properties.PropertiesFileFilter;
import org.cytoscape.io.internal.read.properties.PropertiesReaderFactory;
import org.cytoscape.io.internal.read.vizmap.VizmapXMLFileFilter;
import org.cytoscape.io.internal.read.vizmap.VizmapXMLReaderFactory;
import org.cytoscape.io.internal.read.xgmml.HandlerFactory;
import org.cytoscape.io.internal.read.xgmml.SessionXGMMLFileFilter;
import org.cytoscape.io.internal.read.xgmml.SessionXGMMLNetworkFileFilter;
import org.cytoscape.io.internal.read.xgmml.SessionXGMMLNetworkReaderFactory;
import org.cytoscape.io.internal.read.xgmml.SessionXGMMLNetworkViewFileFilter;
import org.cytoscape.io.internal.read.xgmml.SessionXGMMLNetworkViewReaderFactory;
import org.cytoscape.io.internal.read.xgmml.XGMMLParser;
import org.cytoscape.io.internal.read.xgmml.handler.ReadDataManager;
import org.cytoscape.io.internal.util.GroupUtil;
import org.cytoscape.io.internal.util.ReadCache;
import org.cytoscape.io.internal.util.SUIDUpdater;
import org.cytoscape.io.internal.util.StreamUtilImpl;
import org.cytoscape.io.internal.util.UnrecognizedVisualPropertyManager;
import org.cytoscape.io.internal.util.vizmap.CalculatorConverterFactory;
import org.cytoscape.io.internal.util.vizmap.VisualStyleSerializer;
import org.cytoscape.io.internal.write.CyTableWriterManagerImpl;
import org.cytoscape.io.internal.write.PropertyWriterManagerImpl;
import org.cytoscape.io.internal.write.VizmapWriterManagerImpl;
import org.cytoscape.io.internal.write.datatable.csv.CSVTableWriterFactory;
import org.cytoscape.io.internal.write.properties.PropertiesWriterFactoryImpl;
import org.cytoscape.io.internal.write.session.SessionWriterImpl;
import org.cytoscape.io.internal.write.vizmap.VizmapWriterFactoryImpl;
import org.cytoscape.io.internal.write.xgmml.SessionXGMMLWriterFactory;
import org.cytoscape.io.read.CySessionReader;
import org.cytoscape.io.util.StreamUtil;
import org.cytoscape.model.CyEdge;
import org.cytoscape.model.CyIdentifiable;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyNetworkFactory;
import org.cytoscape.model.CyNetworkManager;
import org.cytoscape.model.CyNetworkTableManager;
import org.cytoscape.model.CyNode;
import org.cytoscape.model.CyTable;
import org.cytoscape.model.CyTableFactory;
import org.cytoscape.model.CyTableManager;
import org.cytoscape.model.internal.CyNetworkFactoryImpl;
import org.cytoscape.model.internal.CyNetworkManagerImpl;
import org.cytoscape.model.internal.CyNetworkTableManagerImpl;
import org.cytoscape.model.internal.CyRootNetworkManagerImpl;
import org.cytoscape.model.internal.CyTableFactoryImpl;
import org.cytoscape.model.internal.CyTableManagerImpl;
import org.cytoscape.model.subnetwork.CyRootNetworkManager;
import org.cytoscape.property.CyProperty;
import org.cytoscape.property.SimpleCyProperty;
import org.cytoscape.service.util.CyServiceRegistrar;
import org.cytoscape.session.CyNetworkNaming;
import org.cytoscape.session.CySession;
import org.cytoscape.model.CyTableMetadata;
import org.cytoscape.view.model.CyNetworkView;
import org.cytoscape.view.model.CyNetworkViewFactory;
import org.cytoscape.view.model.View;
import org.cytoscape.view.model.internal.network.CyNetworkViewFactoryProviderImpl;
import org.cytoscape.view.presentation.RenderingEngineManager;
import org.cytoscape.view.presentation.property.BasicVisualLexicon;
import org.cytoscape.view.vizmap.VisualMappingFunctionFactory;
import org.cytoscape.view.vizmap.VisualMappingManager;
import org.cytoscape.view.vizmap.VisualStyle;
import org.cytoscape.view.vizmap.VisualStyleFactory;
import org.cytoscape.view.vizmap.internal.VisualStyleFactoryImpl;
import org.cytoscape.view.vizmap.internal.mappings.ContinuousMappingFactory;
import org.cytoscape.view.vizmap.internal.mappings.DiscreteMappingFactory;
import org.cytoscape.view.vizmap.internal.mappings.PassthroughMappingFactory;
import org.cytoscape.view.vizmap.mappings.BoundaryRangeValues;
import org.cytoscape.view.vizmap.mappings.ContinuousMapping;
import org.cytoscape.view.vizmap.mappings.DiscreteMapping;
import org.cytoscape.view.vizmap.mappings.PassthroughMapping;
import org.cytoscape.work.TaskMonitor;
import org.junit.Test;

/**
 * Off-screen benchmark of saving and loading a large Cytoscape 3 session (.cys) through the production
 * io-impl writer ({@link SessionWriterImpl}) and reader ({@link Cy3SessionReaderImpl}).
 * <p>
 * Skipped unless {@code -Dsession.benchmark=true}. Sizes: {@code -Dsession.benchmark.nodes} (100000),
 * {@code -Dsession.benchmark.edges} (200000), {@code -Dsession.benchmark.reps} (3),
 * {@code -Dsession.benchmark.discrete} (entries in an extra per-node discrete mapping, 0),
 * {@code -Dsession.benchmark.dir} (where the .cys is written, java.io.tmpdir),
 * {@code -Dsession.benchmark.mode} (both, save or load), {@code -Dsession.benchmark.buffered} (also time a save
 * through a BufferedOutputStream, true), {@code -Dsession.benchmark.apply} (time style.apply after load, true).
 * <p>
 * Run from io-impl/impl:
 * <pre>
 * mvn -o -q test -Dtest=SessionBenchmark -Dsession.benchmark=true -Dsurefire.failIfNoSpecifiedTests=false \
 *     -DargLine="-Xmx12g"
 * </pre>
 * Save stages are timed from the writer's own status messages; load stages by zip entry type
 * (first pass: networks, tables, styles; second pass: views) plus the reader's post-processing steps.
 * Zip-only costs (inflate all entries, deflate the same bytes) are measured separately. The model, view and
 * vizmap objects are the real implementations; services are wired through a plain map, and the event
 * helper drops all events (the app's CyEventHelperImpl batches them, which this does not cost).
 */
public class SessionBenchmark {

	private static final int NODES = Integer.getInteger("session.benchmark.nodes", 100_000);
	private static final int EDGES = Integer.getInteger("session.benchmark.edges", 200_000);
	private static final int REPS = Integer.getInteger("session.benchmark.reps", 3);
	private static final int DISCRETE = Integer.getInteger("session.benchmark.discrete", 0);
	private static final String DIR = System.getProperty("session.benchmark.dir", System.getProperty("java.io.tmpdir"));
	private static final String[] TYPES = { "protein", "gene", "rna", "metabolite", "complex", "drug", "pathway",
			"disease", "tissue", "other" };

	// ---------------------------------------------------------------------------------------------------------
	// Wiring
	// ---------------------------------------------------------------------------------------------------------

	/** An event helper that drops everything, so the benchmark measures I/O and not event bookkeeping. */
	static class NullEventHelper implements CyEventHelper {
		@Override public <E extends CyEvent<?>> void fireEvent(E event) { }
		@Override public <S, P, E extends CyPayloadEvent<S, P>> void addEventPayload(S source, P payload, Class<E> eventType) { }
		@Override public void silenceEventSource(Object eventSource) { }
		@Override public void unsilenceEventSource(Object eventSource) { }
		@Override public void flushPayloadEvents() { }
		@Override public void flushPayloadEvents(Object eventSource) { }
	}

	/** One application's worth of services. Each load gets a fresh one, so loaded networks can be collected. */
	static class Env {
		final Map<String, Object> services = new HashMap<>();
		final CyServiceRegistrar registrar;
		final CyEventHelper eventHelper = new NullEventHelper();
		final CyNetworkTableManagerImpl netTblMgr = new CyNetworkTableManagerImpl();
		final CyNetworkManagerImpl netMgr;
		final CyTableManagerImpl tblMgr;
		final CyTableFactory tblFactory;
		final CyNetworkFactory netFactory;
		final CyRootNetworkManager rootNetMgr = new CyRootNetworkManagerImpl();
		final DVisualLexicon lexicon = new DVisualLexicon();
		final CyNetworkViewFactory viewFactory;
		final VisualStyleFactory styleFactory;
		final VisualMappingFunctionFactory continuousFactory, discreteFactory, passthroughFactory;
		VisualStyle currentStyle;

		Env() {
			registrar = (CyServiceRegistrar) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { CyServiceRegistrar.class }, (proxy, method, args) -> {
						if (method.getName().equals("getService")) {
							Class<?> type = (Class<?>) args[0];
							if (args.length > 1) {
								Object s = services.get(type.getName() + args[1]);
								if (s != null) return s;
							}
							return services.get(type.getName());
						}
						if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
						if (method.getName().equals("equals")) return proxy == args[0];
						if (method.getName().equals("toString")) return "BenchmarkRegistrar";
						return null; // register/unregister: ignore
					});

			put(CyEventHelper.class, eventHelper);
			put(CyNetworkNaming.class, mock(CyNetworkNaming.class, withSettings().stubOnly()));
			put(EquationCompiler.class, mock(EquationCompiler.class, withSettings().stubOnly()));

			netMgr = new CyNetworkManagerImpl(registrar);
			tblMgr = new CyTableManagerImpl(netTblMgr, netMgr, registrar);
			var tf = new CyTableFactoryImpl(eventHelper, registrar);
			tblFactory = tf;
			netFactory = new CyNetworkFactoryImpl(eventHelper, tblMgr, netTblMgr, tf, registrar);
			viewFactory = new CyNetworkViewFactoryProviderImpl(registrar).createNetworkViewFactory(lexicon, "org.cytoscape.ding");

			put(CyNetworkTableManager.class, netTblMgr);
			put(CyNetworkManager.class, netMgr);
			put(CyTableManager.class, tblMgr);
			put(CyTableFactory.class, tblFactory);
			put(CyNetworkFactory.class, netFactory);
			put(CyRootNetworkManager.class, rootNetMgr);

			var renderer = mock(NetworkViewRenderer.class, withSettings().stubOnly());
			when(renderer.getNetworkViewFactory()).thenReturn(viewFactory);
			when(renderer.getId()).thenReturn("org.cytoscape.ding");
			@SuppressWarnings("unchecked")
			var engineFactory = (org.cytoscape.view.presentation.RenderingEngineFactory<CyNetwork>)
					mock(org.cytoscape.view.presentation.RenderingEngineFactory.class, withSettings().stubOnly());
			when(engineFactory.getVisualLexicon()).thenReturn(lexicon);
			when(renderer.getRenderingEngineFactory(org.mockito.ArgumentMatchers.anyString())).thenReturn(engineFactory);
			var appMgr = mock(CyApplicationManager.class, withSettings().stubOnly());
			when(appMgr.getDefaultNetworkViewRenderer()).thenReturn(renderer);
			when(appMgr.getCurrentNetworkViewRenderer()).thenReturn(renderer);
			when(appMgr.getNetworkViewRenderer("org.cytoscape.ding")).thenReturn(renderer);
			put(CyApplicationManager.class, appMgr);

			var engineMgr = mock(RenderingEngineManager.class, withSettings().stubOnly());
			when(engineMgr.getDefaultVisualLexicon()).thenReturn(lexicon);
			when(engineMgr.getRenderingEngines(org.mockito.ArgumentMatchers.any())).thenReturn(Collections.emptyList());
			put(RenderingEngineManager.class, engineMgr);

			continuousFactory = new ContinuousMappingFactory(registrar);
			discreteFactory = new DiscreteMappingFactory(registrar);
			passthroughFactory = new PassthroughMappingFactory(registrar);
			services.put(VisualMappingFunctionFactory.class.getName() + "(mapping.type=continuous)", continuousFactory);
			services.put(VisualMappingFunctionFactory.class.getName() + "(mapping.type=discrete)", discreteFactory);
			services.put(VisualMappingFunctionFactory.class.getName() + "(mapping.type=passthrough)", passthroughFactory);
			styleFactory = new VisualStyleFactoryImpl(registrar, passthroughFactory);
			put(VisualStyleFactory.class, styleFactory);

			var vmMgr = (VisualMappingManager) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { VisualMappingManager.class }, (proxy, method, args) -> {
						switch (method.getName()) {
							case "getVisualStyle": case "getDefaultVisualStyle": case "getCurrentVisualStyle":
								return currentStyle;
							case "getAllVisualStyles":
								return currentStyle == null ? Collections.emptySet() : Collections.singleton(currentStyle);
							case "getAllVisualLexicon":
								return Collections.singleton(lexicon);
							case "hashCode": return System.identityHashCode(proxy);
							case "equals": return proxy == args[0];
							default: return null;
						}
					});
			put(VisualMappingManager.class, vmMgr);
			put(CyGroupManager.class, mock(CyGroupManager.class, withSettings().stubOnly()));
			put(CyGroupFactory.class, mock(CyGroupFactory.class, withSettings().stubOnly()));
		}

		void put(Class<?> type, Object service) {
			services.put(type.getName(), service);
		}
	}

	/** Records the time of every status message, so stages can be read off the task's own progress reports. */
	static class TimingMonitor implements TaskMonitor {
		final List<String> messages = new ArrayList<>();
		final List<Long> times = new ArrayList<>();

		@Override public void setStatusMessage(String msg) { messages.add(msg); times.add(System.nanoTime()); }
		@Override public void setTitle(String title) { }
		@Override public void setProgress(double progress) { }
		@Override public void showMessage(Level level, String message) { }

		/** Duration of each stage, from its status message until the next one (or {@code end}). */
		Map<String, Double> stages(long end) {
			var result = new LinkedHashMap<String, Double>();
			for (int i = 0; i < messages.size(); i++) {
				long stop = i + 1 < times.size() ? times.get(i + 1) : end;
				result.merge(messages.get(i), ms(times.get(i), stop), Double::sum);
			}
			return result;
		}
	}

	/** Times each zip entry the reader handles, by kind of entry. */
	static class TimedCy3SessionReader extends Cy3SessionReaderImpl {
		final Map<String, Double> entryTimes = new LinkedHashMap<>();
		final Map<String, Double> passTimes = new LinkedHashMap<>();
		private int pass;

		TimedCy3SessionReader(InputStream is, ReadCache cache, GroupUtil groupUtil, SUIDUpdater suidUpdater,
				CyNetworkReaderManagerImpl netReaderMgr, CyPropertyReaderManagerImpl propReaderMgr,
				VizmapReaderManagerImpl vizmapReaderMgr, CSVCyReaderFactory csvFactory, CyServiceRegistrar registrar) {
			super(is, cache, groupUtil, suidUpdater, netReaderMgr, propReaderMgr, vizmapReaderMgr, csvFactory, registrar);
		}

		@Override
		protected void readSessionFile(TaskMonitor tm) throws Exception {
			long t0 = System.nanoTime();
			super.readSessionFile(tm);
			passTimes.put("pass " + (++pass), ms(t0, System.nanoTime()));
		}

		@Override
		protected void handleEntry(InputStream is, String entryName) throws Exception {
			long t0 = System.nanoTime();
			super.handleEntry(is, entryName);
			String kind;
			if (entryName.contains("/views/")) kind = "network views (xgmml)";
			else if (entryName.contains("/networks/")) kind = "networks (xgmml)";
			else if (entryName.endsWith(".cytable")) kind = "tables (cytable csv)";
			else if (entryName.endsWith("cytables.xml")) kind = "table state (xml)";
			else if (entryName.endsWith("session_vizmap.xml")) kind = "styles (xml)";
			else if (entryName.contains("/properties/")) kind = "properties";
			else kind = "other";
			entryTimes.merge((pass == 0 ? "1st pass: " : "2nd pass: ") + kind, ms(t0, System.nanoTime()), Double::sum);
		}
	}

	// ---------------------------------------------------------------------------------------------------------
	// Session content
	// ---------------------------------------------------------------------------------------------------------

	static class Content {
		CyNetwork network;
		CyNetworkView view;
		VisualStyle style;
		CySession session;
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	static Content buildContent(Env env) {
		var rnd = new Random(42);
		var c = new Content();
		var net = env.netFactory.createNetwork();
		net.getRow(net).set(CyNetwork.NAME, "Benchmark network");

		var nodeTable = net.getDefaultNodeTable();
		nodeTable.createColumn("score", Double.class, false);
		nodeTable.createColumn("degree", Integer.class, false);
		nodeTable.createColumn("type", String.class, false);
		nodeTable.createColumn("description", String.class, false);
		nodeTable.createListColumn("aliases", String.class, false);
		var edgeTable = net.getDefaultEdgeTable();
		edgeTable.createColumn("weight", Double.class, false);
		edgeTable.createColumn("evidence", String.class, false);

		var nodes = new ArrayList<CyNode>(NODES);
		for (int i = 0; i < NODES; i++) {
			var n = net.addNode();
			nodes.add(n);
			var row = net.getRow(n);
			row.set(CyNetwork.NAME, "node" + i);
			row.set("score", rnd.nextDouble() * 100);
			row.set("degree", 0);
			row.set("type", TYPES[rnd.nextInt(TYPES.length)]);
			row.set("description", "Description of node " + i + " & <friends>");
			row.set("aliases", List.of("alias" + i, "ALT_" + (i * 7)));
		}
		for (int i = 0; i < EDGES; i++) {
			var e = net.addEdge(nodes.get(rnd.nextInt(NODES)), nodes.get(rnd.nextInt(NODES)), true);
			var row = net.getRow(e);
			row.set(CyNetwork.NAME, "node" + e.getSource().getSUID() + " (pp) node" + e.getTarget().getSUID());
			row.set(CyEdge.INTERACTION, "pp");
			row.set("weight", rnd.nextDouble());
			row.set("evidence", rnd.nextBoolean() ? "experimental" : "predicted");
		}
		env.netMgr.addNetwork(net, false);

		var view = env.viewFactory.createNetworkView(net);
		int side = (int) Math.ceil(Math.sqrt(NODES));
		int i = 0;
		for (var nv : view.getNodeViews()) {
			nv.setVisualProperty(BasicVisualLexicon.NODE_X_LOCATION, (double) (i % side) * 40 + rnd.nextDouble());
			nv.setVisualProperty(BasicVisualLexicon.NODE_Y_LOCATION, (double) (i / side) * 40 + rnd.nextDouble());
			if (i % 100 == 0) // 1% bypasses
				nv.setLockedValue(BasicVisualLexicon.NODE_FILL_COLOR, Color.ORANGE);
			i++;
		}
		i = 0;
		for (var ev : view.getEdgeViews()) {
			if (i++ % 100 == 0)
				ev.setLockedValue(BasicVisualLexicon.EDGE_WIDTH, 5.0);
		}

		var style = env.styleFactory.createVisualStyle("Benchmark style");
		style.setDefaultValue(BasicVisualLexicon.NODE_FILL_COLOR, Color.LIGHT_GRAY);
		style.setDefaultValue(BasicVisualLexicon.NODE_SIZE, 30.0);
		style.addVisualMappingFunction((PassthroughMapping) env.passthroughFactory.createVisualMappingFunction(
				CyNetwork.NAME, String.class, BasicVisualLexicon.NODE_LABEL));
		style.addVisualMappingFunction((PassthroughMapping) env.passthroughFactory.createVisualMappingFunction(
				CyEdge.INTERACTION, String.class, BasicVisualLexicon.EDGE_LABEL));
		var fill = (DiscreteMapping<String, java.awt.Paint>) (DiscreteMapping) env.discreteFactory.createVisualMappingFunction(
				"type", String.class, BasicVisualLexicon.NODE_FILL_COLOR);
		for (int t = 0; t < TYPES.length; t++)
			fill.putMapValue(TYPES[t], Color.getHSBColor(t / (float) TYPES.length, 0.6f, 0.9f));
		style.addVisualMappingFunction(fill);
		var size = (ContinuousMapping<Double, Double>) env.continuousFactory.createVisualMappingFunction(
				"score", Double.class, BasicVisualLexicon.NODE_SIZE);
		size.addPoint(0.0, new BoundaryRangeValues<>(10.0, 10.0, 10.0));
		size.addPoint(100.0, new BoundaryRangeValues<>(80.0, 80.0, 80.0));
		style.addVisualMappingFunction(size);
		var width = (ContinuousMapping<Double, Double>) env.continuousFactory.createVisualMappingFunction(
				"weight", Double.class, BasicVisualLexicon.EDGE_WIDTH);
		width.addPoint(0.0, new BoundaryRangeValues<>(1.0, 1.0, 1.0));
		width.addPoint(1.0, new BoundaryRangeValues<>(6.0, 6.0, 6.0));
		style.addVisualMappingFunction(width);
		if (DISCRETE > 0) {
			var tip = (DiscreteMapping<String, String>) env.discreteFactory.createVisualMappingFunction(
					CyNetwork.NAME, String.class, BasicVisualLexicon.NODE_TOOLTIP);
			for (int d = 0; d < DISCRETE; d++)
				tip.putMapValue("node" + d, "Tooltip for node " + d);
			style.addVisualMappingFunction(tip);
		}
		env.currentStyle = style;

		// The same metadata CySessionManagerImpl builds: every SESSION_FILE network table and global table
		var tables = new HashSet<CyTableMetadata>();
		for (var type : List.of(CyNetwork.class, CyNode.class, CyEdge.class)) {
			for (var entry : env.netTblMgr.getTables(net, (Class<? extends CyIdentifiable>) type).entrySet()) {
				if (entry.getValue().getSavePolicy() == org.cytoscape.model.SavePolicy.SESSION_FILE)
					tables.add(new CyTableMetadataImpl.CyTableMetadataBuilder().setCyTable(entry.getValue())
							.setNamespace(entry.getKey()).setType(type).setNetwork(net).build());
			}
		}
		var rootNet = env.rootNetMgr.getRootNetwork(net);
		for (var type : List.of(CyNetwork.class, CyNode.class, CyEdge.class)) {
			for (var entry : env.netTblMgr.getTables(rootNet, (Class<? extends CyIdentifiable>) type).entrySet()) {
				if (entry.getValue().getSavePolicy() == org.cytoscape.model.SavePolicy.SESSION_FILE)
					tables.add(new CyTableMetadataImpl.CyTableMetadataBuilder().setCyTable(entry.getValue())
							.setNamespace(entry.getKey()).setType(type).setNetwork(rootNet).build());
			}
		}

		var props = new Properties();
		for (int p = 0; p < 50; p++)
			props.setProperty("benchmark.property." + p, "value " + p);
		var cyProps = new SimpleCyProperty<>("session", props, Properties.class, CyProperty.SavePolicy.SESSION_FILE);

		c.network = net;
		c.view = view;
		c.style = style;
		c.session = new CySession.Builder()
				.networks(Set.of(net))
				.networkViews(Set.of(view))
				.visualStyles(Set.of(style))
				.tables(tables)
				.properties(Set.of(cyProps))
				.build();
		return c;
	}

	// ---------------------------------------------------------------------------------------------------------
	// Save and load
	// ---------------------------------------------------------------------------------------------------------

	static Map<String, Double> save(Env env, CySession session, File file, boolean buffered) throws Exception {
		var streamUtil = new StreamUtilImpl(env.registrar);
		var readCache = new ReadCache(env.registrar);
		var cys3Filter = new SessionFileFilter(new String[] { "cys" }, new String[] { "application/zip" },
				"Cytoscape 3 Session", DataCategory.SESSION, "3.0.0", streamUtil);
		var sessionTableFilter = new org.cytoscape.io.BasicCyFileFilter(new String[] { "cytable" },
				new String[] { "text/plain" }, "Session Table", DataCategory.TABLE, streamUtil);
		var sessXgmmlFileFilter = new SessionXGMMLFileFilter(new String[] { "xgmml" },
				new String[] { "text/xgmml" }, "Cy3 Session XGMML", DataCategory.NETWORK, readCache, streamUtil);
		var propertiesFilter = new PropertiesFileFilter(new String[] { "props", "properties" }, new String[] {},
				"Java Properties", DataCategory.PROPERTIES, streamUtil);
		var bookmarksFilter = new org.cytoscape.io.internal.read.bookmarks.BookmarkFileFilter(new String[] { "xml" },
				new String[] {}, "Bookmark XML", DataCategory.PROPERTIES, streamUtil);
		var vizmapXMLFilter = new VizmapXMLFileFilter(new String[] { "xml" }, new String[] {}, "Style XML",
				DataCategory.VIZMAP, streamUtil);

		var unrecognized = new UnrecognizedVisualPropertyManager(env.registrar);
		var groupUtil = new GroupUtil(env.registrar);
		var serializer = new VisualStyleSerializer(new CalculatorConverterFactory(), env.registrar);

		var propertyWriterMgr = new PropertyWriterManagerImpl();
		propertyWriterMgr.addCyWriterFactory(new PropertiesWriterFactoryImpl(propertiesFilter), Map.of());
		var tableWriterMgr = new CyTableWriterManagerImpl();
		tableWriterMgr.addCyWriterFactory(new CSVTableWriterFactory(sessionTableFilter, true, true, true, false), Map.of());
		var vizmapWriterMgr = new VizmapWriterManagerImpl();
		vizmapWriterMgr.addCyWriterFactory(new VizmapWriterFactoryImpl(vizmapXMLFilter, serializer), Map.of());
		var xgmmlWriterFactory = new SessionXGMMLWriterFactory(sessXgmmlFileFilter, unrecognized, env.registrar);

		var fos = new FileOutputStream(file);
		final OutputStream os = buffered ? new BufferedOutputStream(fos, 1 << 16) : fos;
		var tm = new TimingMonitor();
		long t0 = System.nanoTime();
		try (os) {
			var writer = new SessionWriterImpl(os, session, propertyWriterMgr, tableWriterMgr, vizmapWriterMgr,
					xgmmlWriterFactory, bookmarksFilter, propertiesFilter, sessionTableFilter, vizmapXMLFilter,
					groupUtil, env.registrar);
			writer.run(tm);
		}
		long end = System.nanoTime();
		var stages = tm.stages(end);
		stages.put("TOTAL save", ms(t0, end));
		return stages;
	}

	static class LoadResult {
		Map<String, Double> stages = new LinkedHashMap<>();
		CySession session;
	}

	static LoadResult load(Env env, File file) throws Exception {
		var streamUtil = new StreamUtilImpl(env.registrar);
		var readCache = new ReadCache(env.registrar);
		var groupUtil = new GroupUtil(env.registrar);
		var suidUpdater = new SUIDUpdater();
		var unrecognized = new UnrecognizedVisualPropertyManager(env.registrar);
		var readDataManager = new ReadDataManager(readCache, suidUpdater, groupUtil, env.registrar);
		var parser = new XGMMLParser(new HandlerFactory(readDataManager), readDataManager);

		var netFilter = new SessionXGMMLNetworkFileFilter(new String[] { "xgmml" }, new String[] { "text/xgmml" },
				"CYS Network XGMML", DataCategory.NETWORK, readCache, streamUtil);
		var viewFilter = new SessionXGMMLNetworkViewFileFilter(new String[] { "xgmml" },
				new String[] { "text/xgmml" }, "CYS View XGMML", DataCategory.NETWORK, readCache, streamUtil);
		var sessionTableFilter = new org.cytoscape.io.BasicCyFileFilter(new String[] { "cytable" },
				new String[] { "text/plain" }, "Session Table", DataCategory.TABLE, streamUtil);
		var propertiesFilter = new PropertiesFileFilter(new String[] { "props", "properties" }, new String[] {},
				"Java Properties", DataCategory.PROPERTIES, streamUtil);
		var vizmapXMLFilter = new VizmapXMLFileFilter(new String[] { "xml" }, new String[] {}, "Style XML",
				DataCategory.VIZMAP, streamUtil);

		var netReaderMgr = new CyNetworkReaderManagerImpl(streamUtil);
		netReaderMgr.addInputStreamTaskFactory(new SessionXGMMLNetworkReaderFactory(netFilter, readDataManager,
				parser, unrecognized, env.registrar), Map.of());
		netReaderMgr.addInputStreamTaskFactory(new SessionXGMMLNetworkViewReaderFactory(viewFilter, readDataManager,
				parser, unrecognized, env.registrar), Map.of());
		var propReaderMgr = new CyPropertyReaderManagerImpl(streamUtil);
		propReaderMgr.addInputStreamTaskFactory(new PropertiesReaderFactory(propertiesFilter), Map.of());
		var vizmapReaderMgr = new VizmapReaderManagerImpl(streamUtil);
		var serializer = new VisualStyleSerializer(new CalculatorConverterFactory(), env.registrar);
		vizmapReaderMgr.addInputStreamTaskFactory(new VizmapXMLReaderFactory(vizmapXMLFilter, serializer), Map.of());
		var csvFactory = new CSVCyReaderFactory(sessionTableFilter, true, true, env.registrar);

		var result = new LoadResult();
		var tm = new TimingMonitor();
		long t0 = System.nanoTime();
		// Same stream the app opens: OpenSessionTask reads a FileInputStream through CySessionReaderManager,
		// whose GenericReaderManager wraps it in a BufferedInputStream for mark/reset.
		var reader = new TimedCy3SessionReader(new BufferedInputStream(new FileInputStream(file)), readCache,
				groupUtil, suidUpdater, netReaderMgr, propReaderMgr, vizmapReaderMgr, csvFactory, env.registrar);
		reader.run(tm);
		long end = System.nanoTime();

		result.stages.putAll(reader.entryTimes);
		reader.passTimes.forEach((k, v) -> result.stages.put("zip " + k + " (incl. entries)", v));
		tm.stages(end).forEach((k, v) -> result.stages.put("post: " + k, v));
		result.stages.put("TOTAL load", ms(t0, end));
		result.session = reader.getSession();
		return result;
	}

	/** Inflate every entry and drop the bytes: the zip cost of a load, without parsing. */
	static Map<String, Long> inflateAll(File file, Map<String, Double> out) throws Exception {
		var sizes = new LinkedHashMap<String, Long>();
		var buf = new byte[1 << 16];
		long t0 = System.nanoTime();
		try (var zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(file)))) {
			ZipEntry e;
			while ((e = zis.getNextEntry()) != null) {
				long n = 0;
				int r;
				while ((r = zis.read(buf)) > 0)
					n += r;
				sizes.put(e.getName(), n);
			}
		}
		out.put("zip only: inflate all entries", ms(t0, System.nanoTime()));
		return sizes;
	}

	/** Deflate the same uncompressed bytes into a new zip: the zip cost of a save, without serializing. */
	static void deflateAll(File file, File scratch, Map<String, Double> out) throws Exception {
		var entries = new LinkedHashMap<String, byte[]>();
		try (var zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(file)))) {
			ZipEntry e;
			while ((e = zis.getNextEntry()) != null)
				entries.put(e.getName(), zis.readAllBytes());
		}
		for (boolean buffered : new boolean[] { false, true }) {
			long t0 = System.nanoTime();
			OutputStream os = new FileOutputStream(scratch);
			if (buffered)
				os = new BufferedOutputStream(os, 1 << 16);
			try (var zos = new ZipOutputStream(os)) {
				for (var en : entries.entrySet()) {
					zos.putNextEntry(new ZipEntry(en.getKey()));
					// Writers hand the zip stream ~8 KB chunks (OutputStreamWriter's encoder buffer)
					byte[] b = en.getValue();
					for (int off = 0; off < b.length; off += 8192)
						zos.write(b, off, Math.min(8192, b.length - off));
					zos.closeEntry();
				}
			}
			out.put("zip only: deflate all entries" + (buffered ? " (buffered file)" : " (unbuffered file, as app)"),
					ms(t0, System.nanoTime()));
		}
		// Compression level trade-off (the app uses the default, level 6)
		for (int level : new int[] { 1, 3 }) {
			long t0 = System.nanoTime();
			try (var zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(scratch), 1 << 16))) {
				zos.setLevel(level);
				for (var en : entries.entrySet()) {
					zos.putNextEntry(new ZipEntry(en.getKey()));
					zos.write(en.getValue());
					zos.closeEntry();
				}
			}
			out.put(String.format(Locale.ROOT, "zip only: deflate all entries at level %d (%,d bytes vs %,d)", level,
					scratch.length(), file.length()), ms(t0, System.nanoTime()));
		}
		scratch.delete();
	}

	/** What CySessionManagerImpl.restoreVisualStyles does to each restored view. */
	static double applyStyle(Env env, CySession session) {
		VisualStyle style = session.getVisualStyles().iterator().next();
		long t0 = System.nanoTime();
		for (var view : session.getNetworkViews())
			style.apply(view);
		return ms(t0, System.nanoTime());
	}

	@Test
	public void benchmark() throws Exception {
		assumeTrue("Set -Dsession.benchmark=true to run", Boolean.getBoolean("session.benchmark"));
		System.out.printf(Locale.ROOT, "%nSession benchmark: %,d nodes, %,d edges, %d reps, JVM %s, max heap %d MB%n",
				NODES, EDGES, REPS, System.getProperty("java.version"), Runtime.getRuntime().maxMemory() >> 20);

		var env = new Env();
		long t0 = System.nanoTime();
		var content = buildContent(env);
		System.out.printf(Locale.ROOT, "Built content in %.0f ms%n", ms(t0, System.nanoTime()));

		var file = new File(DIR, "session-benchmark.cys");
		var saveRuns = new ArrayList<Map<String, Double>>();
		var bufferedRuns = new ArrayList<Map<String, Double>>();
		var loadRuns = new ArrayList<Map<String, Double>>();

		// session.benchmark.mode: both (default), save or load -- one side only, e.g. for a profile of it
		String mode = System.getProperty("session.benchmark.mode", "both");
		boolean doSave = !mode.equals("load");
		boolean doLoad = !mode.equals("save");

		// Warm-up: one save and one load, not reported
		save(env, content.session, file, false);
		if (doLoad)
			load(new Env(), file);

		boolean bufferedToo = doSave && Boolean.parseBoolean(System.getProperty("session.benchmark.buffered", "true"));
		for (int r = 0; doSave && r < REPS; r++) {
			gc();
			saveRuns.add(save(env, content.session, file, false));
			if (bufferedToo) {
				gc();
				bufferedRuns.add(save(env, content.session, file, true));
			}
		}
		// Leave the app-like (unbuffered) file behind for loading
		save(env, content.session, file, false);

		for (int r = 0; doLoad && r < REPS; r++) {
			gc();
			var loadEnv = new Env();
			var res = load(loadEnv, file);
			if (Boolean.parseBoolean(System.getProperty("session.benchmark.apply", "true"))) {
				try {
					res.stages.put("after load: style.apply(view) (CySessionManager)", applyStyle(loadEnv, res.session));
				} catch (Throwable t) {
					if (r == 0) System.out.println("style.apply skipped: " + t);
				}
			}
			verify(res.session);
			loadRuns.add(res.stages);
		}

		var zipTimes = new LinkedHashMap<String, Double>();
		var sizes = inflateAll(file, zipTimes);
		deflateAll(file, new File(DIR, "session-benchmark-deflate.zip"), zipTimes);

		System.out.printf(Locale.ROOT, "%n.cys file: %,d bytes compressed%n", file.length());
		sizes.forEach((name, n) -> System.out.printf(Locale.ROOT, "  %,14d  %s%n", n, name.replaceFirst("^[^/]+/", "")));

		if (doSave)
			report("SAVE (app path: ZipOutputStream on an unbuffered FileOutputStream)", saveRuns);
		if (bufferedToo)
			report("SAVE (same, FileOutputStream wrapped in a 64 KB BufferedOutputStream)", bufferedRuns);
		if (doLoad)
			report("LOAD", loadRuns);
		System.out.println("\nZIP ONLY (median of 1)");
		zipTimes.forEach((k, v) -> System.out.printf(Locale.ROOT, "  %10.1f ms  %s%n", v, k));
	}

	private static void verify(CySession session) {
		var net = session.getNetworks().iterator().next();
		if (net.getNodeCount() != NODES || net.getEdgeCount() != EDGES)
			throw new AssertionError("Loaded " + net.getNodeCount() + " nodes / " + net.getEdgeCount() + " edges");
		var view = session.getNetworkViews().iterator().next();
		if (view.getNodeViews().size() != NODES)
			throw new AssertionError("Loaded view has " + view.getNodeViews().size() + " node views");
		Object score = net.getDefaultNodeTable().getAllRows().get(NODES / 2).get("score", Double.class);
		if (score == null)
			throw new AssertionError("Node table not restored");
	}

	private static void report(String title, List<Map<String, Double>> runs) {
		System.out.println("\n" + title + " — median of " + runs.size() + " (min .. max)");
		for (var key : runs.get(0).keySet()) {
			var values = new ArrayList<Double>();
			for (var run : runs)
				if (run.containsKey(key)) values.add(run.get(key));
			Collections.sort(values);
			System.out.printf(Locale.ROOT, "  %10.1f ms  (%8.1f .. %8.1f)  %s%n", values.get(values.size() / 2),
					values.get(0), values.get(values.size() - 1), key);
		}
	}

	private static void gc() {
		System.gc();
		System.gc();
	}

	static double ms(long t0, long t1) {
		return (t1 - t0) / 1e6;
	}
}
