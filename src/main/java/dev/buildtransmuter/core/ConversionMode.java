package dev.buildtransmuter.core;

import java.util.Locale;

/** What a scanned build is turned into. The lower-case name is the "mode" value used in the JSON files. */
public enum ConversionMode {
	WEAPONS(0xFFE5484D),
	FOOD(0xFFF2A93B),
	ARMOURY(0xFF4C8DF6),
	UTILITY(0xFF3DBE7B),
	ORE(0xFFB26BF2);

	private static final ConversionMode[] VALUES = values();

	private final int color;

	ConversionMode(int color) {
		this.color = color;
	}

	/** ARGB accent colour used by the wireframe and the screens. */
	public int color() {
		return this.color;
	}

	public String id() {
		return this.name().toLowerCase(Locale.ROOT);
	}

	public String translationKey() {
		return "mode.buildtransmuter." + this.id();
	}

	public ConversionMode cycle(int step) {
		return VALUES[Math.floorMod(this.ordinal() + step, VALUES.length)];
	}

	/** Never throws, so a bad packet or old save cannot crash anything. */
	public static ConversionMode byIndex(int index) {
		return index >= 0 && index < VALUES.length ? VALUES[index] : WEAPONS;
	}

	public static ConversionMode byId(String id) {
		for (ConversionMode mode : VALUES) {
			if (mode.id().equals(id)) {
				return mode;
			}
		}

		return null;
	}
}
