package dev.buildtransmuter.core;

import java.util.Arrays;

/**
 * Describes a scanned build independently of where it stands or which way it faces.
 *
 * <p>The hash covers every block's type and relative position, so moving a single block changes it.
 * Moving the whole build, or turning it by 90, 180 or 270 degrees, does not.
 */
public record BuildFingerprint(
		long hash,
		int blockCount,
		int uniqueBlocks,
		int sizeX,
		int sizeY,
		int sizeZ,
		double symmetry,
		double surfaceDetail,
		double complexity
) {
	/**
	 * @param x       block positions; y and z have the same length
	 * @param type    index into {@code typeIds} for each position
	 * @param typeIds registry names, for example "minecraft:stone"
	 */
	public static BuildFingerprint compute(int[] x, int[] y, int[] z, int[] type, String[] typeIds) {
		int count = x.length;

		if (count == 0) {
			throw new IllegalArgumentException("Cannot fingerprint an empty build");
		}

		int minX = Arrays.stream(x).min().getAsInt();
		int minY = Arrays.stream(y).min().getAsInt();
		int minZ = Arrays.stream(z).min().getAsInt();
		int sizeX = Arrays.stream(x).max().getAsInt() - minX + 1;
		int sizeY = Arrays.stream(y).max().getAsInt() - minY + 1;
		int sizeZ = Arrays.stream(z).max().getAsInt() - minZ + 1;

		long[] typeHashes = new long[typeIds.length];

		for (int i = 0; i < typeIds.length; i++) {
			typeHashes[i] = Hashing.string(typeIds[i]);
		}

		// 0 = empty, otherwise type + 1. Only as large as the occupied part of the scan region.
		int[] grid = new int[sizeX * sizeY * sizeZ];
		int[] typeCounts = new int[typeIds.length];
		long[] rotations = new long[4];

		for (int i = 0; i < count; i++) {
			int px = x[i] - minX;
			int py = y[i] - minY;
			int pz = z[i] - minZ;
			long blockHash = typeHashes[type[i]];

			grid[index(px, py, pz, sizeX, sizeZ)] = type[i] + 1;
			typeCounts[type[i]]++;

			// Sums do not depend on visiting order, so each rotation is just another running total.
			rotations[0] += cell(blockHash, px, py, pz);
			rotations[1] += cell(blockHash, sizeZ - 1 - pz, py, px);
			rotations[2] += cell(blockHash, sizeX - 1 - px, py, sizeZ - 1 - pz);
			rotations[3] += cell(blockHash, pz, py, sizeX - 1 - px);
		}

		long layout = rotations[0];

		for (long rotation : rotations) {
			if (Long.compareUnsigned(rotation, layout) < 0) {
				layout = rotation;
			}
		}

		long composition = 0;
		int unique = 0;

		for (int i = 0; i < typeIds.length; i++) {
			if (typeCounts[i] > 0) {
				composition += Hashing.mix(typeHashes[i] ^ typeCounts[i] * 0x9e3779b97f4a7c15L);
				unique++;
			}
		}

		long hash = Hashing.mix(layout);
		hash = Hashing.mix(hash ^ composition);
		hash = Hashing.mix(hash ^ ((long) Math.max(sizeX, sizeZ) << 40 | (long) sizeY << 20 | Math.min(sizeX, sizeZ)));

		int exposedFaces = 0;
		int mirroredX = 0;
		int mirroredZ = 0;

		for (int i = 0; i < count; i++) {
			int px = x[i] - minX;
			int py = y[i] - minY;
			int pz = z[i] - minZ;
			int self = type[i] + 1;

			if (px == 0 || grid[index(px - 1, py, pz, sizeX, sizeZ)] == 0) exposedFaces++;
			if (px == sizeX - 1 || grid[index(px + 1, py, pz, sizeX, sizeZ)] == 0) exposedFaces++;
			if (py == 0 || grid[index(px, py - 1, pz, sizeX, sizeZ)] == 0) exposedFaces++;
			if (py == sizeY - 1 || grid[index(px, py + 1, pz, sizeX, sizeZ)] == 0) exposedFaces++;
			if (pz == 0 || grid[index(px, py, pz - 1, sizeX, sizeZ)] == 0) exposedFaces++;
			if (pz == sizeZ - 1 || grid[index(px, py, pz + 1, sizeX, sizeZ)] == 0) exposedFaces++;

			if (grid[index(sizeX - 1 - px, py, pz, sizeX, sizeZ)] == self) mirroredX++;
			if (grid[index(px, py, sizeZ - 1 - pz, sizeX, sizeZ)] == self) mirroredZ++;
		}

		double symmetry = Math.max(mirroredX, mirroredZ) / (double) count;
		double detail = exposedFaces / (6.0 * count);
		double variety = Math.min(1.0, Math.log(unique) / Math.log(16));
		// Tiny builds are trivially symmetric and exposed, so they only earn part of the score.
		double sizeFactor = Math.min(1.0, count / 32.0);
		double complexity = sizeFactor * (0.40 * variety + 0.35 * Math.min(1.0, detail * 1.5) + 0.25 * symmetry);

		return new BuildFingerprint(hash, count, unique, sizeX, sizeY, sizeZ, symmetry, detail, complexity);
	}

	/** Short form shown to players. */
	public String shortCode() {
		return String.format("%08X", (int) (this.hash >>> 32));
	}

	private static int index(int x, int y, int z, int sizeX, int sizeZ) {
		return (y * sizeZ + z) * sizeX + x;
	}

	private static long cell(long blockHash, int x, int y, int z) {
		return Hashing.mix(blockHash ^ ((long) x << 42 | (long) y << 21 | z) * 0xd6e8feb86659fd93L);
	}
}
