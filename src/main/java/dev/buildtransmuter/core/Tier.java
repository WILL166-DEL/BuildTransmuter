package dev.buildtransmuter.core;

import java.util.Locale;

public enum Tier {
	BASIC,
	MID,
	HIGH,
	MYTHIC;

	private static final Tier[] VALUES = values();

	public String id() {
		return this.name().toLowerCase(Locale.ROOT);
	}

	public String translationKey() {
		return "tier.buildtransmuter." + this.id();
	}

	public static Tier byIndex(int index) {
		return VALUES[Math.clamp(index, 0, VALUES.length - 1)];
	}
}
