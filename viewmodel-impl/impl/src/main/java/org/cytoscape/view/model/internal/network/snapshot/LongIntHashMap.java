package org.cytoscape.view.model.internal.network.snapshot;

/**
 * A minimal map from long keys to int values (open addressing, linear probing), so looking up the position of
 * a SUID needs no boxing. Filled once and then only read, so it may be read by several threads.
 */
final class LongIntHashMap {

	private static final int MISSING = -1;

	private final long[] keys;
	private final int[] values;
	private final int mask;
	private int size;
	private boolean hasZeroKey;
	private int zeroValue = MISSING;

	LongIntHashMap(int expectedSize) {
		int capacity = Integer.highestOneBit(Math.max(4, expectedSize * 2 - 1)) << 1;
		keys = new long[capacity];
		values = new int[capacity];
		mask = capacity - 1;
	}

	private static int hash(long key) {
		long h = key * 0x9E3779B97F4A7C15L;
		return (int) (h ^ (h >>> 32));
	}

	/** Adds the key, which must not be present yet; the map must not grow beyond its expected size. */
	void put(long key, int value) {
		if (key == 0) {
			hasZeroKey = true;
			zeroValue = value;
			return;
		}
		int i = hash(key) & mask;
		while (keys[i] != 0) {
			if (keys[i] == key) {
				values[i] = value;
				return;
			}
			i = (i + 1) & mask;
		}
		keys[i] = key;
		values[i] = value;
		size++;
	}

	/** Returns the value for the key, or -1 if it is not present. */
	int get(long key) {
		if (key == 0)
			return hasZeroKey ? zeroValue : MISSING;
		int i = hash(key) & mask;
		long k;
		while ((k = keys[i]) != 0) {
			if (k == key)
				return values[i];
			i = (i + 1) & mask;
		}
		return MISSING;
	}

	int size() {
		return size + (hasZeroKey ? 1 : 0);
	}
}
