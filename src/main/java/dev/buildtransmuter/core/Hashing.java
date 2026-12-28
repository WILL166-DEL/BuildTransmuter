package dev.buildtransmuter.core;

/** Small, stable hash functions. Results never depend on the JVM, the world seed or registry order. */
public final class Hashing {
	private Hashing() {
	}

	/** FNV-1a over the characters of a string. */
	public static long string(String text) {
		long hash = 0xcbf29ce484222325L;

		for (int i = 0; i < text.length(); i++) {
			hash ^= text.charAt(i);
			hash *= 0x100000001b3L;
		}

		return mix(hash);
	}

	/** SplitMix64 finaliser. */
	public static long mix(long value) {
		value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
		value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
		return value ^ (value >>> 31);
	}

	/** Deterministic random numbers for a given seed. */
	public static final class Random {
		private long state;

		public Random(long seed) {
			this.state = seed;
		}

		public long nextLong() {
			this.state += 0x9e3779b97f4a7c15L;
			return mix(this.state);
		}

		public int nextInt(int bound) {
			return (int) Long.remainderUnsigned(this.nextLong(), bound);
		}
	}
}
