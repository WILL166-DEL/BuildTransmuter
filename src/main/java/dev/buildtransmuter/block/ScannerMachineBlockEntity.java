package dev.buildtransmuter.block;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.serialization.Codec;
import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;

import dev.buildtransmuter.BuildTransmuter;
import dev.buildtransmuter.ModContent;
import dev.buildtransmuter.ModTags;
import dev.buildtransmuter.config.ModConfig;
import dev.buildtransmuter.core.BuildFingerprint;
import dev.buildtransmuter.core.BuildScore;
import dev.buildtransmuter.core.ConversionMode;
import dev.buildtransmuter.core.OutputSelector;
import dev.buildtransmuter.data.OutputEntry;
import dev.buildtransmuter.data.TransmuteData;
import dev.buildtransmuter.menu.ScannerMachineMenu;

public class ScannerMachineBlockEntity extends BlockEntity implements WorldlyContainer, MenuProvider {
	public static final int OUTPUT_SLOTS = 9;
	private static final int[] ALL_SLOTS = {0, 1, 2, 3, 4, 5, 6, 7, 8};

	private final NonNullList<ItemStack> items = NonNullList.withSize(OUTPUT_SLOTS, ItemStack.EMPTY);
	private final List<Long> usedBlueprints = new ArrayList<>();

	private @Nullable UUID owner;
	private ConversionMode mode = ConversionMode.WEAPONS;
	private boolean consume = BuildTransmuter.config().consumeBlocksByDefault;
	private @Nullable BlockPos corner1;
	private @Nullable BlockPos corner2;
	private long readyAt;
	private @Nullable ScanJob job;

	/** Numbers the open screen needs; Minecraft keeps the client's copy up to date. */
	private final ContainerData menuData = new ContainerData() {
		@Override
		public int get(int index) {
			ScanRegion region = ScannerMachineBlockEntity.this.region();

			return switch (index) {
				case ScannerMachineMenu.DATA_MODE -> ScannerMachineBlockEntity.this.mode.ordinal();
				case ScannerMachineMenu.DATA_CONSUME -> ScannerMachineBlockEntity.this.consume ? 1 : 0;
				case ScannerMachineMenu.DATA_PROGRESS -> ScannerMachineBlockEntity.this.progress();
				case ScannerMachineMenu.DATA_SIZE_X -> region == null ? 0 : region.sizeX();
				case ScannerMachineMenu.DATA_SIZE_Y -> region == null ? 0 : region.sizeY();
				case ScannerMachineMenu.DATA_SIZE_Z -> region == null ? 0 : region.sizeZ();
				case ScannerMachineMenu.DATA_COOLDOWN -> ScannerMachineBlockEntity.this.cooldownSeconds();
				default -> 0;
			};
		}

		@Override
		public void set(int index, int value) {
			// Only ever changed on the server through the methods below.
		}

		@Override
		public int getCount() {
			return ScannerMachineMenu.DATA_COUNT;
		}
	};

	public ScannerMachineBlockEntity(BlockPos pos, BlockState state) {
		super(ModContent.SCANNER_MACHINE_ENTITY, pos, state);
	}

	// ---- Settings -------------------------------------------------------------------------------

	public void setOwner(UUID owner) {
		this.owner = owner;
		this.setChanged();
	}

	public boolean mayUse(ServerPlayer player) {
		if (player.isSpectator() || !player.checkPermission(BuildTransmuter.id("use"), true)) {
			return false;
		}

		return !BuildTransmuter.config().ownerOnly
				|| this.owner == null
				|| this.owner.equals(player.getUUID())
				|| player.checkPermission(BuildTransmuter.id("bypass_owner"), PermissionLevel.ADMINS);
	}

	public ConversionMode mode() {
		return this.mode;
	}

	public void setMode(ConversionMode mode) {
		if (this.mode != mode) {
			this.mode = mode;
			this.setChanged();
			// Each mode has its own pitch, so players can tell them apart by ear.
			this.playSound(SoundEvents.BEACON_POWER_SELECT, 0.6F, 0.8F + 0.2F * mode.ordinal());
		}
	}

	public boolean consumesBuild() {
		return this.consume;
	}

	public void setConsume(boolean consume) {
		this.consume = consume;
		this.setChanged();
	}

	public @Nullable BlockPos corner1() {
		return this.corner1;
	}

	public @Nullable BlockPos corner2() {
		return this.corner2;
	}

	public @Nullable ScanRegion region() {
		return this.corner1 == null || this.corner2 == null ? null : ScanRegion.between(this.corner1, this.corner2);
	}

	/** Applies new corners if they are within the limits. Returns an error message, or null on success. */
	public @Nullable Component setCorners(@Nullable BlockPos first, @Nullable BlockPos second) {
		ModConfig config = BuildTransmuter.config();
		BlockPos a = first != null ? first : second;
		BlockPos b = second != null ? second : first;

		if (a != null) {
			ScanRegion region = ScanRegion.between(a, b);

			if (region.reachFrom(this.worldPosition) > config.maxRegionDistance) {
				return Component.translatable("message.buildtransmuter.region_too_far", config.maxRegionDistance);
			}

			if (region.volume() > config.maxScanVolume) {
				return Component.translatable("message.buildtransmuter.region_too_big", region.volume(), config.maxScanVolume);
			}
		}

		this.corner1 = first == null ? null : first.immutable();
		this.corner2 = second == null ? null : second.immutable();
		this.setChanged();
		return null;
	}

	/** -1 when idle, otherwise 0 to 100. */
	public int progress() {
		return this.job == null ? -1 : this.job.progressPercent();
	}

	private int cooldownSeconds() {
		return this.level == null ? 0 : (int) Math.clamp((this.readyAt - this.level.getGameTime() + 19) / 20, 0L, (long) Short.MAX_VALUE);
	}

	// ---- Scanning -------------------------------------------------------------------------------

	/** Checks everything that can be checked up front and starts the scan. The caller has already checked access. */
	public void startScan(ServerPlayer player) {
		if (!(this.level instanceof ServerLevel serverLevel)) {
			return;
		}

		ScanRegion region = this.region();

		if (this.job != null) {
			tell(player, "message.buildtransmuter.busy");
		} else if (this.cooldownSeconds() > 0) {
			tell(player, "message.buildtransmuter.cooldown", this.cooldownSeconds());
		} else if (region == null) {
			tell(player, "message.buildtransmuter.no_region");
		} else if (region.volume() > BuildTransmuter.config().maxScanVolume) {
			tell(player, "message.buildtransmuter.region_too_big", region.volume(), BuildTransmuter.config().maxScanVolume);
		} else if (!isLoaded(serverLevel, region)) {
			tell(player, "message.buildtransmuter.unloaded");
		} else {
			this.job = new ScanJob(player.getUUID(), this.mode, this.consume, region);
			this.setLit(true);
			this.playSound(SoundEvents.BEACON_ACTIVATE, 0.8F, 1.4F);
			tell(player, "message.buildtransmuter.started", Component.translatable(this.mode.translationKey()));
		}
	}

	public static void serverTick(Level level, BlockPos pos, BlockState state, ScannerMachineBlockEntity machine) {
		if (!(level instanceof ServerLevel serverLevel)) {
			return;
		}

		if (machine.job != null) {
			machine.tickScan(serverLevel, machine.job);
		} else if (state.getValue(ScannerMachineBlock.LIT)) {
			// The world was closed during a scan.
			machine.setLit(false);
		}
	}

	private void tickScan(ServerLevel level, ScanJob scan) {
		ModConfig config = BuildTransmuter.config();
		int end = Math.min(scan.volume, scan.cursor + config.cellsPerTick);

		while (scan.cursor < end) {
			BlockPos pos = scan.cell(scan.cursor++);

			// Looking up a block in an unloaded chunk would load it, so check first.
			if (!level.hasChunkAt(pos)) {
				this.abort(level, scan, "message.buildtransmuter.unloaded");
				return;
			}

			BlockState state = level.getBlockState(pos);

			if (counts(level, pos, state)) {
				if (scan.positions.size() >= config.maxScannedBlocks) {
					this.abort(level, scan, "message.buildtransmuter.too_many_blocks", config.maxScannedBlocks);
					return;
				}

				scan.positions.add(pos);
				scan.states.add(state);
			}
		}

		this.scanEffects(level, scan, config);
		scan.age++;

		if (scan.cursor >= scan.volume) {
			this.finish(level, scan);
		}
	}

	/** Air, plants, fluids, unbreakable blocks and anything that stores data (chests, machines) are skipped and left alone. */
	private static boolean counts(ServerLevel level, BlockPos pos, BlockState state) {
		return !state.isAir()
				&& !state.hasBlockEntity()
				&& !state.is(ModTags.SCAN_IGNORED)
				&& state.getDestroySpeed(level, pos) >= 0.0F;
	}

	private void finish(ServerLevel level, ScanJob scan) {
		ServerPlayer player = level.getServer().getPlayerList().getPlayer(scan.player);

		if (player == null) {
			this.abort(level, scan, "message.buildtransmuter.player_left");
			return;
		}

		if (scan.positions.isEmpty()) {
			this.abort(level, scan, "message.buildtransmuter.empty");
			return;
		}

		// Every block must still be there, otherwise it could be mined and counted. Comparing blocks rather
		// than exact states lets leaves, crops and redstone keep changing on their own.
		for (int i = 0; i < scan.positions.size(); i++) {
			BlockPos pos = scan.positions.get(i);

			if (!level.hasChunkAt(pos) || level.getBlockState(pos).getBlock() != scan.states.get(i).getBlock()) {
				this.abort(level, scan, "message.buildtransmuter.changed");
				return;
			}
		}

		ModConfig config = BuildTransmuter.config();
		Analysis analysis = analyze(scan, config);
		List<ItemStack> outputs = createOutputs(level, scan.mode, analysis, config);

		if (outputs.isEmpty()) {
			this.abort(level, scan, "message.buildtransmuter.too_small");
			return;
		}

		boolean giveItems = scan.consume || config.blueprintGivesItems;

		if (!scan.consume && giveItems && this.usedBlueprints.contains(analysis.seed())) {
			this.abort(level, scan, "message.buildtransmuter.blueprint_used");
			return;
		}

		if (giveItems && !this.insert(outputs, true)) {
			this.abort(level, scan, "message.buildtransmuter.output_full");
			return;
		}

		if (scan.consume) {
			if (!mayRemoveAll(level, player, scan, config)) {
				this.abort(level, scan, "message.buildtransmuter.protected");
				return;
			}

			removeBuild(level, scan, config);
		} else if (giveItems) {
			this.rememberBlueprint(analysis.seed(), config);
		}

		if (giveItems) {
			this.insert(outputs, false);
		}

		this.job = null;
		this.readyAt = level.getGameTime() + config.cooldownSeconds * 20L;
		this.setLit(false);
		this.setChanged();
		this.playSound(SoundEvents.PLAYER_LEVELUP, 0.7F, 1.0F + 0.15F * analysis.score().tier().ordinal());

		if (config.scanParticles) {
			level.sendParticles(ParticleTypes.END_ROD, this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 1.2,
					this.worldPosition.getZ() + 0.5, 30, 0.3, 0.4, 0.3, 0.05);
		}

		report(player, scan, analysis, outputs, giveItems);
	}

	private record Analysis(BuildFingerprint print, BuildScore score, long seed) {
	}

	private static Analysis analyze(ScanJob scan, ModConfig config) {
		int count = scan.positions.size();
		int[] x = new int[count];
		int[] y = new int[count];
		int[] z = new int[count];
		int[] type = new int[count];
		Map<Block, Integer> palette = new LinkedHashMap<>();
		List<BlockState> samples = new ArrayList<>();

		for (int i = 0; i < count; i++) {
			BlockPos pos = scan.positions.get(i);
			BlockState state = scan.states.get(i);
			Integer index = palette.get(state.getBlock());

			if (index == null) {
				index = palette.size();
				palette.put(state.getBlock(), index);
				samples.add(state);
			}

			x[i] = pos.getX();
			y[i] = pos.getY();
			z[i] = pos.getZ();
			type[i] = index;
		}

		String[] ids = new String[samples.size()];
		int[] counts = new int[samples.size()];
		int[] values = new int[samples.size()];
		int[] grades = new int[samples.size()];

		for (int index : type) {
			counts[index]++;
		}

		for (int i = 0; i < samples.size(); i++) {
			TransmuteData.Material material = TransmuteData.material(samples.get(i));
			ids[i] = BuiltInRegistries.BLOCK.getKey(samples.get(i).getBlock()).toString();
			values[i] = material.value();
			grades[i] = material.grade();
		}

		BuildFingerprint print = BuildFingerprint.compute(x, y, z, type, ids);
		BuildScore score = BuildScore.compute(print, counts, values, grades,
				config.minMaterialShare, config.tierMultipliers, config.complexityBonus, config.conserveValue);
		return new Analysis(print, score, OutputSelector.seed(print, scan.mode));
	}

	private static List<ItemStack> createOutputs(ServerLevel level, ConversionMode mode, Analysis analysis, ModConfig config) {
		BuildScore score = analysis.score();
		List<OutputSelector.Pick<OutputEntry>> picks = OutputSelector.select(
				analysis.seed(), score.budget(), score.tier(), config.maxOutputStacks, tier -> TransmuteData.outputs(mode, tier));

		return picks.stream()
				.map(pick -> pick.entry().createStack(pick.count(), score.quality(), level.registryAccess()))
				.filter(stack -> !stack.isEmpty())
				.toList();
	}

	/** All or nothing: one protected block cancels the whole conversion before anything is removed. */
	private static boolean mayRemoveAll(ServerLevel level, ServerPlayer player, ScanJob scan, ModConfig config) {
		if (!player.getAbilities().mayBuild) {
			return false;
		}

		for (int i = 0; i < scan.positions.size(); i++) {
			BlockPos pos = scan.positions.get(i);

			// Covers spawn protection and the world border.
			if (!level.mayInteract(player, pos)) {
				return false;
			}

			// Claim mods listen to this event, so a claimed block says no here.
			if (config.respectBreakProtection
					&& !PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, player, pos, scan.states.get(i), null)) {
				return false;
			}
		}

		return true;
	}

	private static void removeBuild(ServerLevel level, ScanJob scan, ModConfig config) {
		int count = scan.positions.size();
		int particleStep = Math.max(1, count / 150);

		// First remove everything silently. Updating neighbours straight away would make torches,
		// rails and redstone in the build pop off as items after they were already counted.
		for (int i = 0; i < count; i++) {
			BlockPos pos = scan.positions.get(i);
			BlockState replacement = level.getBlockState(pos).getFluidState().createLegacyBlock();
			level.setBlock(pos, replacement, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);

			if (config.scanParticles && i % particleStep == 0) {
				level.sendParticles(ParticleTypes.POOF, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 2, 0.25, 0.25, 0.25, 0.02);
			}
		}

		// Then let the surroundings react: sand falls, water flows, attached blocks outside the region drop.
		for (BlockPos pos : scan.positions) {
			level.getBlockState(pos).updateNeighbourShapes(level, pos, Block.UPDATE_ALL);
			level.updateNeighborsAt(pos, Blocks.AIR);
		}
	}

	private void rememberBlueprint(long seed, ModConfig config) {
		this.usedBlueprints.add(seed);

		while (this.usedBlueprints.size() > config.rememberedBlueprints) {
			this.usedBlueprints.removeFirst();
		}
	}

	private void abort(ServerLevel level, ScanJob scan, String key, Object... args) {
		this.job = null;
		this.setLit(false);
		this.playSound(SoundEvents.BEACON_DEACTIVATE, 0.8F, 1.0F);

		ServerPlayer player = level.getServer().getPlayerList().getPlayer(scan.player);

		if (player != null) {
			tell(player, key, args);
		}
	}

	private static void report(ServerPlayer player, ScanJob scan, Analysis analysis, List<ItemStack> outputs, boolean gaveItems) {
		MutableComponent list = Component.empty();

		for (int i = 0; i < outputs.size(); i++) {
			ItemStack stack = outputs.get(i);
			list.append(i == 0 ? "" : ", ").append(stack.getCount() + "x ").append(stack.getHoverName());
		}

		player.sendSystemMessage(Component.translatable(
				gaveItems ? "message.buildtransmuter.result" : "message.buildtransmuter.preview",
				Component.translatable(analysis.score().tier().translationKey()),
				Component.translatable(scan.mode.translationKey()),
				analysis.print().blockCount(),
				analysis.print().shortCode(),
				list
		));
	}

	private void scanEffects(ServerLevel level, ScanJob scan, ModConfig config) {
		if (config.scanParticles && scan.age % 2 == 0) {
			BlockPos head = scan.cell(Math.min(scan.cursor, scan.volume - 1));
			double y = head.getY() + 0.5;

			// Two beams sweeping along the layer being read.
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, scan.min.getX() + scan.sizeX / 2.0, y, head.getZ() + 0.5,
					Math.min(40, 6 + scan.sizeX), scan.sizeX / 4.0, 0.0, 0.0, 0.0);
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, head.getX() + 0.5, y, scan.min.getZ() + scan.sizeZ / 2.0,
					Math.min(40, 6 + scan.sizeZ), 0.0, 0.0, scan.sizeZ / 4.0, 0.0);
		}

		if (scan.age % 8 == 0) {
			this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.7F, 0.6F + scan.progressPercent() / 100.0F);
		}
	}

	private static boolean isLoaded(ServerLevel level, ScanRegion region) {
		for (int chunkX = region.min().getX() >> 4; chunkX <= region.max().getX() >> 4; chunkX++) {
			for (int chunkZ = region.min().getZ() >> 4; chunkZ <= region.max().getZ() >> 4; chunkZ++) {
				if (!level.hasChunkAt(new BlockPos(chunkX << 4, region.min().getY(), chunkZ << 4))) {
					return false;
				}
			}
		}

		return true;
	}

	private void setLit(boolean lit) {
		if (this.level != null && this.getBlockState().getValue(ScannerMachineBlock.LIT) != lit) {
			this.level.setBlock(this.worldPosition, this.getBlockState().setValue(ScannerMachineBlock.LIT, lit), Block.UPDATE_ALL);
		}
	}

	private void playSound(SoundEvent sound, float volume, float pitch) {
		if (this.level != null && BuildTransmuter.config().scanSounds) {
			this.level.playSound(null, this.worldPosition, sound, SoundSource.BLOCKS, volume, pitch);
		}
	}

	private static void tell(ServerPlayer player, String key, Object... args) {
		player.sendOverlayMessage(Component.translatable(key, args));
	}

	// ---- Output slots ---------------------------------------------------------------------------

	/** Adds stacks to the output slots. With simulate, only reports whether they would all fit. */
	private boolean insert(List<ItemStack> stacks, boolean simulate) {
		List<ItemStack> slots = new ArrayList<>();
		this.items.forEach(stack -> slots.add(stack.copy()));

		for (ItemStack stack : stacks) {
			ItemStack rest = stack.copy();

			for (int i = 0; i < slots.size() && !rest.isEmpty(); i++) {
				ItemStack slot = slots.get(i);

				if (!slot.isEmpty() && ItemStack.isSameItemSameComponents(slot, rest)) {
					int moved = Math.min(rest.getCount(), slot.getMaxStackSize() - slot.getCount());
					slot.grow(moved);
					rest.shrink(moved);
				}
			}

			for (int i = 0; i < slots.size() && !rest.isEmpty(); i++) {
				if (slots.get(i).isEmpty()) {
					slots.set(i, rest.copy());
					rest = ItemStack.EMPTY;
				}
			}

			if (!rest.isEmpty()) {
				return false;
			}
		}

		if (!simulate) {
			for (int i = 0; i < slots.size(); i++) {
				this.items.set(i, slots.get(i));
			}

			this.setChanged();
		}

		return true;
	}

	@Override
	public int getContainerSize() {
		return OUTPUT_SLOTS;
	}

	@Override
	public boolean isEmpty() {
		return this.items.stream().allMatch(ItemStack::isEmpty);
	}

	@Override
	public ItemStack getItem(int slot) {
		return this.items.get(slot);
	}

	@Override
	public ItemStack removeItem(int slot, int count) {
		ItemStack result = ContainerHelper.removeItem(this.items, slot, count);

		if (!result.isEmpty()) {
			this.setChanged();
		}

		return result;
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		return ContainerHelper.takeItem(this.items, slot);
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		this.items.set(slot, stack);
		this.setChanged();
	}

	@Override
	public void clearContent() {
		this.items.clear();
	}

	@Override
	public boolean stillValid(Player player) {
		return Container.stillValidBlockEntity(this, player);
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return false;
	}

	@Override
	public int[] getSlotsForFace(Direction side) {
		return ALL_SLOTS;
	}

	@Override
	public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
		return false;
	}

	@Override
	public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
		return true;
	}

	// ---- Menu and saving ------------------------------------------------------------------------

	@Override
	public Component getDisplayName() {
		return Component.translatable("block.buildtransmuter.scanner_machine");
	}

	@Override
	public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
		return new ScannerMachineMenu(containerId, inventory, this, this.menuData);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		ContainerHelper.saveAllItems(output, this.items);
		output.storeNullable("owner", UUIDUtil.CODEC, this.owner);
		output.storeNullable("corner1", BlockPos.CODEC, this.corner1);
		output.storeNullable("corner2", BlockPos.CODEC, this.corner2);
		output.putInt("mode", this.mode.ordinal());
		output.putBoolean("consume", this.consume);
		output.putLong("ready_at", this.readyAt);
		output.store("used_blueprints", Codec.LONG.listOf(), List.copyOf(this.usedBlueprints));
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		this.items.clear();
		ContainerHelper.loadAllItems(input, this.items);
		this.owner = input.read("owner", UUIDUtil.CODEC).orElse(null);
		this.corner1 = input.read("corner1", BlockPos.CODEC).orElse(null);
		this.corner2 = input.read("corner2", BlockPos.CODEC).orElse(null);
		this.mode = ConversionMode.byIndex(input.getIntOr("mode", 0));
		this.consume = input.getBooleanOr("consume", BuildTransmuter.config().consumeBlocksByDefault);
		this.readyAt = input.getLongOr("ready_at", 0L);
		this.usedBlueprints.clear();
		this.usedBlueprints.addAll(input.read("used_blueprints", Codec.LONG.listOf()).orElse(List.of()));
	}
}
