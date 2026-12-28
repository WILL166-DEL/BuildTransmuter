package dev.buildtransmuter.block;

import net.minecraft.core.BlockPos;

/** An inclusive box between two corners. */
public record ScanRegion(BlockPos min, BlockPos max) {
	public static ScanRegion between(BlockPos a, BlockPos b) {
		return new ScanRegion(
				new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ())),
				new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()))
		);
	}

	public int sizeX() {
		return this.max.getX() - this.min.getX() + 1;
	}

	public int sizeY() {
		return this.max.getY() - this.min.getY() + 1;
	}

	public int sizeZ() {
		return this.max.getZ() - this.min.getZ() + 1;
	}

	public long volume() {
		return (long) this.sizeX() * this.sizeY() * this.sizeZ();
	}

	/** Largest distance along one axis from a position to the far side of this region. */
	public int reachFrom(BlockPos pos) {
		int x = Math.max(Math.abs(this.min.getX() - pos.getX()), Math.abs(this.max.getX() - pos.getX()));
		int y = Math.max(Math.abs(this.min.getY() - pos.getY()), Math.abs(this.max.getY() - pos.getY()));
		int z = Math.max(Math.abs(this.min.getZ() - pos.getZ()), Math.abs(this.max.getZ() - pos.getZ()));
		return Math.max(x, Math.max(y, z));
	}
}
