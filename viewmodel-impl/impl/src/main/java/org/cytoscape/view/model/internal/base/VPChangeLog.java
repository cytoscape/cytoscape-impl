package org.cytoscape.view.model.internal.base;

import java.util.Arrays;

/**
 * The SUIDs of the views whose watched visual properties changed, in order. Shared by a store and its
 * snapshots, which remember how long the log was when they were taken, so the views changed between two
 * snapshots can be read back. Only recent changes are kept.
 */
public final class VPChangeLog {

	private static final int MAX_KEPT = 1 << 16;

	private long[] suids = new long[64];
	private int count;
	private long first; // sequence number of suids[0]

	synchronized void add(long suid) {
		if (count == MAX_KEPT) {
			int drop = MAX_KEPT / 2;
			System.arraycopy(suids, drop, suids, 0, count - drop);
			count -= drop;
			first += drop;
		}
		if (count == suids.length)
			suids = Arrays.copyOf(suids, count * 2);
		suids[count++] = suid;
	}

	/** The sequence number the next change will get. */
	synchronized long end() {
		return first + count;
	}

	/**
	 * The SUIDs changed from sequence number {@code from} up to {@code to}, possibly with repeats, or null if
	 * some of them are no longer kept or there are more than {@code max}.
	 */
	synchronized long[] between(long from, long to, int max) {
		if (from < first || to > first + count || from > to || to - from > max)
			return null;
		int start = (int) (from - first);
		return Arrays.copyOfRange(suids, start, start + (int) (to - from));
	}
}
