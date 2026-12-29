package dev.buildtransmuter.deathmatch;

import dev.buildtransmuter.core.Hashing;

/** The shape of the arena around its middle (0, 0). Nothing here touches Minecraft. */
public final class ArenaLayout {
	/** Tallest cover, in blocks above the floor. */
	public static final int MAX_COVER = 4;
	private static final int CELL = 9;
	private static final int OPEN_CENTER = 7;
	private static final int SPAWN_MARGIN = 8;

	private ArenaLayout() {
	}

	/** Height of the cover standing at this spot, or 0 for open floor. */
	public static int coverAt(int radius, int x, int z) {
		double distance = Math.sqrt((double) x * x + (double) z * z);

		if (distance < OPEN_CENTER || Math.abs(distance - spawnRadius(radius)) < 3.5) {
			return 0;
		}

		// One piece of cover per cell, chosen from the cell's position so the arena is always the same.
		int cellX = Math.floorDiv(x, CELL);
		int cellZ = Math.floorDiv(z, CELL);
		int inX = Math.floorMod(x, CELL);
		int inZ = Math.floorMod(z, CELL);
		long roll = Hashing.mix(cellX * 341873128712L + cellZ * 132897987541L);

		return switch ((int) Long.remainderUnsigned(roll, 5)) {
			case 0 -> inX >= 3 && inX <= 4 && inZ >= 3 && inZ <= 4 ? 4 : 0; // pillar
			case 1 -> inZ == 4 && inX >= 2 && inX <= 6 ? 2 : 0; // wall
			case 2 -> inX == 4 && inZ >= 2 && inZ <= 6 ? 2 : 0; // wall
			case 3 -> inX >= 2 && inX <= 5 && inZ >= 2 && inZ <= 5 && (inX == 2 || inZ == 2) ? 2 : 0; // corner
			default -> 0;
		};
	}

	public static boolean isLight(int x, int z) {
		return Math.floorMod(x, 6) == 0 && Math.floorMod(z, 6) == 0;
	}

	public static boolean isCenter(int x, int z) {
		return Math.abs(x) <= 1 && Math.abs(z) <= 1;
	}

	public static int spawnRadius(int radius) {
		return Math.max(2, radius - SPAWN_MARGIN);
	}

	/** Spot number {@code index} of {@code count}, evenly spaced around a circle. Returns {x, z}. */
	public static int[] spawn(int radius, int index, int count) {
		double angle = Math.PI * 2 * index / Math.max(1, count);
		return new int[] {
				(int) Math.round(Math.cos(angle) * spawnRadius(radius)),
				(int) Math.round(Math.sin(angle) * spawnRadius(radius))
		};
	}
}
