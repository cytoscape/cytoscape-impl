package org.cytoscape.layout.elk.internal;

/*
 * #%L
 * Cytoscape ELK Layout Impl (layout-elk-impl)
 * $Id:$
 * $HeadURL:$
 * %%
 * Copyright (C) 2026 The Cytoscape Consortium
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

import java.util.function.Supplier;

import org.eclipse.elk.alg.layered.options.LayeredMetaDataProvider;
import org.eclipse.elk.alg.layered.options.LayeredOptions;
import org.eclipse.elk.core.data.LayoutMetaDataService;

/**
 * Runs ELK code with this bundle's class loader as the context class loader, and makes sure the
 * ELK Layered algorithm is registered with ELK's meta data service exactly once.
 * <p>
 * ELK finds its algorithms through {@link java.util.ServiceLoader}, which looks at the context
 * class loader. Inside OSGi that is not the class loader of the bundle ELK is embedded in, so the
 * lookup can come back empty; registering the provider explicitly covers that case.
 * <p>
 * The work runs on a thread of its own with a large stack: some ELK phases (the connected
 * components search, for one) recurse once per node along a path, and overflow an ordinary
 * thread's stack on networks of a few ten thousand nodes. The stack is only reserved, not
 * committed, so the size costs nothing until it is used.
 */
final class ElkSupport {

	private static final long STACK_SIZE = 1L << 30; // 1 GiB reserved

	private static boolean initialized;

	private ElkSupport() {
	}

	static <T> T call(Supplier<T> body) {
		Object[] result = new Object[1];
		Throwable[] failure = new Throwable[1];

		Runnable work = () -> {
			try {
				ensureInitialized();
				result[0] = body.get();
			} catch (Throwable t) {
				failure[0] = t;
			}
		};

		var worker = new Thread(null, work, "ELK layout", STACK_SIZE);
		worker.setContextClassLoader(ElkSupport.class.getClassLoader());
		worker.setDaemon(true);
		worker.start();

		boolean interrupted = false;
		while (true) {
			try {
				worker.join();
				break;
			} catch (InterruptedException e) {
				// ELK stops through its progress monitor's cancel check; keep waiting for it to return
				interrupted = true;
			}
		}
		if (interrupted)
			Thread.currentThread().interrupt();

		if (failure[0] instanceof RuntimeException re)
			throw re;
		if (failure[0] instanceof Error err)
			throw err;
		if (failure[0] != null)
			throw new RuntimeException(failure[0]);

		@SuppressWarnings("unchecked")
		T value = (T) result[0];
		return value;
	}

	private static synchronized void ensureInitialized() {
		if (initialized)
			return;

		var service = LayoutMetaDataService.getInstance();
		if (service.getAlgorithmData(LayeredOptions.ALGORITHM_ID) == null)
			service.registerLayoutMetaDataProviders(new LayeredMetaDataProvider());

		initialized = true;
	}
}
