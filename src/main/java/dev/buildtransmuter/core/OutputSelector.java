package dev.buildtransmuter.core;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Spends a point budget on entries from a pool. Same seed, budget and pool: same result. */
public final class OutputSelector {
	private OutputSelector() {
	}

	/** What the selector needs to know about something it can pick. */
	public interface Priced {
		int value();

		int weight();

		int maxCount();
	}

	public record Pick<T>(T entry, int count) {
	}

	public static long seed(BuildFingerprint print, ConversionMode mode) {
		return Hashing.mix(print.hash() ^ Hashing.string(mode.id()));
	}

	/**
	 * Tries the build's own tier first and steps down only when nothing there is affordable.
	 *
	 * @return the picks, or an empty list when the build is worth less than the cheapest entry
	 */
	public static <T extends Priced> List<Pick<T>> select(long seed, long budget, Tier tier, int maxStacks, Function<Tier, List<T>> pools) {
		for (int index = tier.ordinal(); index >= 0; index--) {
			List<Pick<T>> picks = fromPool(seed, budget, maxStacks, pools.apply(Tier.byIndex(index)));

			if (!picks.isEmpty()) {
				return picks;
			}
		}

		return List.of();
	}

	private static <T extends Priced> List<Pick<T>> fromPool(long seed, long budget, int maxStacks, List<T> pool) {
		Hashing.Random random = new Hashing.Random(seed);
		List<Pick<T>> picks = new ArrayList<>();
		long remaining = budget;

		for (int slot = 0; slot < maxStacks; slot++) {
			long affordableLimit = remaining;
			List<T> affordable = pool.stream().filter(option -> option.value() <= affordableLimit).toList();

			if (affordable.isEmpty()) {
				break;
			}

			// Avoid giving the same thing twice while there is something else to give.
			List<T> unused = affordable.stream().filter(option -> picks.stream().noneMatch(pick -> pick.entry().equals(option))).toList();
			T entry = pickWeighted(random, unused.isEmpty() ? affordable : unused);
			long fairShare = remaining / (maxStacks - slot);
			int count = (int) Math.clamp(fairShare / entry.value(), 1L, (long) entry.maxCount());

			picks.add(new Pick<>(entry, count));
			remaining -= (long) count * entry.value();
		}

		return picks;
	}

	private static <T extends Priced> T pickWeighted(Hashing.Random random, List<T> entries) {
		int total = 0;

		for (T entry : entries) {
			total += entry.weight();
		}

		int roll = random.nextInt(total);

		for (T entry : entries) {
			roll -= entry.weight();

			if (roll < 0) {
				return entry;
			}
		}

		return entries.getLast();
	}
}
