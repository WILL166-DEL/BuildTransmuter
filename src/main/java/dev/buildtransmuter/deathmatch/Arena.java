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
	/** The wall of the colosseum stands just inside this width. */
	public static final int MAX_SIZE = 100;
	private static final int COLUMNS_PER_TICK = 150;
	private static final int WIDTH = ArenaDesign.RADIUS * 2 + 1;
	/** Top layer of the floor in data/buildtransmuter/dimension/arena.json. */
	private static final int FLOOR_ABOVE_BOTTOM = 3;

	private final ServerLevel level;
	private final int startSize;
	private final int floorY;
	private int nextColumn;

	public Arena(ServerLevel level, int startSize) {
		this.level = level;
		this.startSize = Math.min(MAX_SIZE, startSize);
		this.floorY = level.getMinY() + FLOOR_ABOVE_BOTTOM;
	}

	public ServerLevel level() {
		return this.level;
	}

	// ---- Building -------------------------------------------------------------------------------

	/** Builds or repairs a part of the arena. Spread over several seconds so the countdown does not stutter. */
	public void buildSome() {
		int end = Math.min(WIDTH * WIDTH, this.nextColumn + COLUMNS_PER_TICK);

		for (; this.nextColumn < end; this.nextColumn++) {
			int x = this.nextColumn / WIDTH - ArenaDesign.RADIUS;
			int z = this.nextColumn % WIDTH - ArenaDesign.RADIUS;

			for (int y = ArenaDesign.BOTTOM; y <= ArenaDesign.TOP; y++) {
				this.place(x, y, z);
			}
		}
	}

	public boolean isBuilt() {
		return this.nextColumn >= WIDTH * WIDTH;
	}

	private void place(int x, int y, int z) {
		BlockPos pos = this.toWorld(x, y, z);
		BlockState wanted = block(ArenaDesign.get().tileAt(x, y, z)).defaultBlockState();

		if (this.level.getBlockState(pos) != wanted) {
			this.level.setBlock(pos, wanted, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
	}

	/** Turns a position in {@link ArenaDesign} into one in the world. */
	public BlockPos toWorld(int x, int y, int z) {
		return new BlockPos(x, this.floorY + y, z);
	}

	public static Block block(ArenaTile tile) {
		return switch (tile) {
			case AIR -> Blocks.AIR;
			case DEEPSLATE -> Blocks.POLISHED_DEEPSLATE;
			case DEEPSLATE_TILES -> Blocks.DEEPSLATE_TILES;
			case DEEPSLATE_BRICKS -> Blocks.DEEPSLATE_BRICKS;
			case CRACKED_TILES -> Blocks.CRACKED_DEEPSLATE_TILES;
			case CRACKED_BRICKS -> Blocks.CRACKED_DEEPSLATE_BRICKS;
			case DEEPSLATE_SLAB -> Blocks.POLISHED_DEEPSLATE_SLAB;
			case BLACKSTONE -> Blocks.POLISHED_BLACKSTONE;
			case BLACKSTONE_BRICKS -> Blocks.POLISHED_BLACKSTONE_BRICKS;
			case CHISELED_BLACKSTONE -> Blocks.CHISELED_POLISHED_BLACKSTONE;
			case BLACKSTONE_SLAB -> Blocks.POLISHED_BLACKSTONE_SLAB;
			case GILDED -> Blocks.GILDED_BLACKSTONE;
			case TUFF -> Blocks.POLISHED_TUFF;
			case TUFF_BRICKS -> Blocks.TUFF_BRICKS;
			case CHISELED_TUFF -> Blocks.CHISELED_TUFF_BRICKS;
			case GOLD -> Blocks.GOLD_BLOCK;
			case IRON -> Blocks.IRON_BLOCK;
			case DIAMOND -> Blocks.DIAMOND_BLOCK;
			case REDSTONE -> Blocks.REDSTONE_BLOCK;
			case COAL -> Blocks.COAL_BLOCK;
			case QUARTZ -> Blocks.SMOOTH_QUARTZ;
			case NETHER_BRICKS -> Blocks.NETHER_BRICKS;
			case RED_NETHER_BRICKS -> Blocks.RED_NETHER_BRICKS;
			case SANDSTONE -> Blocks.SMOOTH_SANDSTONE;
			case CUT_SANDSTONE -> Blocks.CUT_SANDSTONE;
			case HONEYCOMB -> Blocks.HONEYCOMB_BLOCK;
			case DARK_PRISMARINE -> Blocks.DARK_PRISMARINE;
			case PRISMARINE_BRICKS -> Blocks.PRISMARINE_BRICKS;
			case PRISMARINE -> Blocks.PRISMARINE;
			case MOSS -> Blocks.MOSS_BLOCK;
			case MOSSY_BRICKS -> Blocks.MOSSY_STONE_BRICKS;
			case OXIDIZED_COPPER -> Blocks.WAXED_OXIDIZED_CUT_COPPER;
			case COPPER -> Blocks.WAXED_COPPER_BLOCK;
			case OBSIDIAN -> Blocks.OBSIDIAN;
			case CRYING_OBSIDIAN -> Blocks.CRYING_OBSIDIAN;
			case AMETHYST -> Blocks.AMETHYST_BLOCK;
			case DIAMOND_ORE -> Blocks.DEEPSLATE_DIAMOND_ORE;
			case EMERALD_ORE -> Blocks.DEEPSLATE_EMERALD_ORE;
			case GOLD_ORE -> Blocks.DEEPSLATE_GOLD_ORE;
			case DARK_OAK -> Blocks.DARK_OAK_PLANKS;
			case SPRUCE -> Blocks.STRIPPED_SPRUCE_WOOD;
			case LAVA -> Blocks.LAVA;
			case MAGMA_LOOK -> Blocks.SHROOMLIGHT;
			case SHROOMLIGHT -> Blocks.SHROOMLIGHT;
			case SEA_LANTERN -> Blocks.SEA_LANTERN;
			case PEARL_LIGHT -> Blocks.PEARLESCENT_FROGLIGHT;
			case SOUL_LANTERN -> Blocks.SOUL_LANTERN;
			case RED_GLASS -> Blocks.RED_STAINED_GLASS;
			case RED_GLASS_LIT -> Blocks.RED_STAINED_GLASS;
			case ORANGE_GLASS -> Blocks.ORANGE_STAINED_GLASS;
			case YELLOW_GLASS -> Blocks.YELLOW_STAINED_GLASS;
			case LIME_GLASS -> Blocks.LIME_STAINED_GLASS;
			case CYAN_GLASS -> Blocks.CYAN_STAINED_GLASS;
			case BLUE_GLASS -> Blocks.BLUE_STAINED_GLASS;
			case BLUE_GLASS_LIT -> Blocks.LIGHT_BLUE_STAINED_GLASS;
			case PURPLE_GLASS -> Blocks.PURPLE_STAINED_GLASS;
			case MAGENTA_GLASS -> Blocks.MAGENTA_STAINED_GLASS;
			case WHITE_GLASS -> Blocks.WHITE_STAINED_GLASS;
			case BLACK_GLASS -> Blocks.BLACK_STAINED_GLASS;
			case RED_WOOL -> Blocks.RED_WOOL;
			case ORANGE_WOOL -> Blocks.ORANGE_WOOL;
			case YELLOW_WOOL -> Blocks.YELLOW_WOOL;
			case GREEN_WOOL -> Blocks.GREEN_WOOL;
			case BLUE_WOOL -> Blocks.BLUE_WOOL;
			case LIGHT_BLUE_WOOL -> Blocks.LIGHT_BLUE_WOOL;
			case PURPLE_WOOL -> Blocks.PURPLE_WOOL;
			case WHITE_WOOL -> Blocks.WHITE_WOOL;
			case LIME -> Blocks.LIME_CONCRETE;
			case YELLOW -> Blocks.YELLOW_CONCRETE;
			case LIGHT_GRAY -> Blocks.LIGHT_GRAY_CONCRETE;
			case BLACK -> Blocks.BLACK_CONCRETE;
		};
	}

	// ---- Border ---------------------------------------------------------------------------------

	private WorldBorder border() {
		return this.level.getWorldBorder();
	}

	public void openBorder() {
		WorldBorder border = this.border();
		border.setCenter(0.5, 0.5);
		border.setSize(this.startSize);
		border.setWarningBlocks(4);
		// Vanilla only hurts players far outside. The match deals its own damage instead.
		border.setDamagePerBlock(0.0);
	}

	public void closeBorder(double finalSize, int ticks) {
		this.border().lerpSizeBetween(this.startSize, finalSize, ticks, this.level.getGameTime());
	}

	public double borderSize() {
		return this.border().getSize();
	}

	public boolean isInsideBorder(Vec3 pos) {
		double half = this.borderSize() / 2.0;
		return Math.abs(pos.x - 0.5) <= half && Math.abs(pos.z - 0.5) <= half;
	}

	// ---- Places ---------------------------------------------------------------------------------

	/** Spot number {@code index} of {@code count}, evenly spaced around a circle that is kept clear of cover. */
	public Vec3 spawn(int index, int count) {
		// A smaller border would leave the outer circle outside, so start around the stage instead.
		int distance = this.startSize >= ArenaDesign.SPAWN_RADIUS * 2 + 4 ? ArenaDesign.SPAWN_RADIUS : 12;
		double angle = Math.PI * 2 * index / Math.max(1, count);
		return new Vec3(Math.round(Math.cos(angle) * distance) + 0.5, this.floorY + 1, Math.round(Math.sin(angle) * distance) + 0.5);
	}

	/** On the stage in the middle. */
	public Vec3 center() {
		return new Vec3(0.5, this.floorY + 2, 0.5);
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
