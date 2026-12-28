package dev.buildtransmuter.block;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import dev.buildtransmuter.core.ConversionMode;

/**
 * A scan in progress. Mode, region and consume setting are fixed when it starts, so changing the machine
 * halfway through cannot mix two setups. Never saved: a restart cancels the scan and the build is untouched.
 */
final class ScanJob {
	final UUID player;
	final ConversionMode mode;
	final boolean consume;
	final BlockPos min;
	final int sizeX;
	final int sizeY;
	final int sizeZ;
	final int volume;

	final List<BlockPos> positions = new ArrayList<>();
	final List<BlockState> states = new ArrayList<>();
	int cursor;
	int age;

	ScanJob(UUID player, ConversionMode mode, boolean consume, ScanRegion region) {
		this.player = player;
		this.mode = mode;
		this.consume = consume;
		this.min = region.min();
		this.sizeX = region.sizeX();
		this.sizeY = region.sizeY();
		this.sizeZ = region.sizeZ();
		this.volume = (int) region.volume();
	}

	/** Cells are visited bottom to top, one layer at a time. */
	BlockPos cell(int index) {
		int layer = this.sizeX * this.sizeZ;
		return this.min.offset(index % this.sizeX, index / layer, index % layer / this.sizeX);
	}

	int progressPercent() {
		return (int) (100L * this.cursor / this.volume);
	}
}
