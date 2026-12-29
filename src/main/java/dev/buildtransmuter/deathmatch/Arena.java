package dev.buildtransmuter.deathmatch;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.Vec3;

import dev.buildtransmuter.BuildTransmuter;

/** The arena's own dimension: its floor, its cover and its moving border. */
public final class Arena {
	public static final ResourceKey<Level> DIMENSION = ResourceKey.create(Registries.DIMENSION, BuildTransmuter.id("arena"));
	private static final int COLUMNS_PER_TICK = 400;
	/** Top layer of the floor in data/buildtransmuter/dimension/arena.json. */
	private static final int FLOOR_ABOVE_BOTTOM = 3;

	private final ServerLevel level;
	private final int radius;
	private final int floorY;
	private int nextColumn;

	public Arena(ServerLevel level, int size) {
		this.level = level;
		this.radius = size / 2;
		this.floorY = level.getMinY() + FLOOR_ABOVE_BOTTOM;
	}

	public ServerLevel level() {
		return this.level;
	}

	// ---- Building -------------------------------------------------------------------------------

	/** Repairs a part of the arena. Spread over many ticks so the countdown does not stutter. */
	public void buildSome() {
		int width = this.radius * 2 + 1;
		int end = Math.min(width * width, this.nextColumn + COLUMNS_PER_TICK);

		for (; this.nextColumn < end; this.nextColumn++) {
			this.buildColumn(this.nextColumn / width - this.radius, this.nextColumn % width - this.radius);
		}
	}

	public boolean isBuilt() {
		int width = this.radius * 2 + 1;
		return this.nextColumn >= width * width;
	}

	private void buildColumn(int x, int z) {
		int cover = ArenaLayout.coverAt(this.radius, x, z);
		this.place(x, 0, z, ArenaLayout.isCenter(x, z) ? Blocks.GOLD_BLOCK
				: ArenaLayout.isLight(x, z) ? Blocks.SEA_LANTERN : Blocks.POLISHED_DEEPSLATE);

		// One layer above the tallest cover, to clear anything left from an earlier match.
		for (int y = 1; y <= ArenaLayout.MAX_COVER + 1; y++) {
			this.place(x, y, z, y > cover ? Blocks.AIR : y == cover ? Blocks.CHISELED_STONE_BRICKS : Blocks.STONE_BRICKS);
		}
	}

	private void place(int x, int y, int z, Block block) {
		BlockPos pos = new BlockPos(x, this.floorY + y, z);
		BlockState wanted = block.defaultBlockState();

		if (this.level.getBlockState(pos) != wanted) {
			this.level.setBlock(pos, wanted, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
	}

	// ---- Border ---------------------------------------------------------------------------------

	private WorldBorder border() {
		return this.level.getWorldBorder();
	}

	public void openBorder() {
		WorldBorder border = this.border();
		border.setCenter(0.5, 0.5);
		border.setSize(this.radius * 2);
		border.setWarningBlocks(4);
		// Vanilla only hurts players far outside. The match deals its own damage instead.
		border.setDamagePerBlock(0.0);
	}

	public void closeBorder(double finalSize, int ticks) {
		this.border().lerpSizeBetween(this.radius * 2, finalSize, ticks, this.level.getGameTime());
	}

	public double borderSize() {
		return this.border().getSize();
	}

	public boolean isInsideBorder(Vec3 pos) {
		double half = this.borderSize() / 2.0;
		return Math.abs(pos.x - 0.5) <= half && Math.abs(pos.z - 0.5) <= half;
	}

	// ---- Places ---------------------------------------------------------------------------------

	public Vec3 spawn(int index, int count) {
		int[] spot = ArenaLayout.spawn(this.radius, index, count);
		return new Vec3(spot[0] + 0.5, this.floorY + 1, spot[1] + 0.5);
	}

	public Vec3 center() {
		return new Vec3(0.5, this.floorY + 1, 0.5);
	}

	/** Above the middle, for spectators. */
	public Vec3 overview() {
		return new Vec3(0.5, this.floorY + 12, 0.5);
	}

	/** The yaw that looks from {@code from} to the middle. */
	public static float facingCenter(Vec3 from) {
		return (float) Math.toDegrees(Math.atan2(from.x - 0.5, 0.5 - from.z));
	}
}
