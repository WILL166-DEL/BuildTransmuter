package dev.buildtransmuter.test;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import dev.buildtransmuter.BuildTransmuter;
import dev.buildtransmuter.ModContent;
import dev.buildtransmuter.block.ScannerMachineBlockEntity;
import dev.buildtransmuter.client.RemoteScreen;
import dev.buildtransmuter.client.ScannerMachineScreen;
import dev.buildtransmuter.core.ConversionMode;
import dev.buildtransmuter.item.RemoteActions;

/** Starts the real game, scans a build in every mode and saves screenshots. Never included in the mod jar. */
@SuppressWarnings("UnstableApiUsage")
public class TransmuteGameTest implements FabricClientGameTest {
	private static final int SIZE = 3;
	private static final int SCAN_TIMEOUT = 100;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getClientLevel().waitForChunksRender();
			BlockPos machinePos = world.getServer().computeOnServer(server -> player(server).blockPosition().offset(2, 0, 3));

			for (ConversionMode mode : ConversionMode.values()) {
				List<String> first = convert(context, world, machinePos, mode, true);
				List<String> second = convert(context, world, machinePos, mode, false);

				BuildTransmuter.LOGGER.info("RESULT {}: {}", mode.id(), first);
				check(!first.isEmpty(), mode.id() + " gave no items");
				check(first.equals(second), mode.id() + " gave " + first + " and then " + second + " for the same build");
			}

			blueprintKeepsBuild(context, world, machinePos);
		}
	}

	/** Builds, scans through the remote's own screen, and returns what ended up in the machine. */
	private static List<String> convert(ClientGameTestContext context, TestSingleplayerContext world, BlockPos machinePos,
			ConversionMode mode, boolean screenshots) {
		prepare(world, machinePos, blockFor(mode));
		context.getInput().lookAt(buildPos(machinePos));
		context.waitTicks(20);

		if (screenshots) {
			context.takeScreenshot("outline_" + mode.id());
		}

		openRemote(context, world);

		// The active mode's button is switched off, and new machines start on Weapons.
		if (mode != ConversionMode.WEAPONS) {
			context.clickScreenButton(mode.translationKey());
			context.waitTicks(10);
		}

		if (screenshots) {
			context.takeScreenshot("remote_" + mode.id());
		}

		context.clickScreenButton("screen.buildtransmuter.scan");
		waitForScan(context, world, machinePos);

		if (screenshots) {
			world.getServer().runOnServer(server -> player(server).openMenu(machine(server, machinePos)));
			context.waitForScreen(ScannerMachineScreen.class);
			context.waitTicks(5);
			context.takeScreenshot("machine_" + mode.id());
			context.setScreen(() -> null);
			context.waitTicks(5);
		}

		check(countBuild(world, machinePos) == 0, mode.id() + " left part of the build standing");
		return world.getServer().computeOnServer(server -> contents(machine(server, machinePos)));
	}

	private static void blueprintKeepsBuild(ClientGameTestContext context, TestSingleplayerContext world, BlockPos machinePos) {
		prepare(world, machinePos, Blocks.IRON_BLOCK);
		world.getServer().runOnServer(server -> machine(server, machinePos).setConsume(false));
		context.waitTicks(20);
		openRemote(context, world);
		context.clickScreenButton("screen.buildtransmuter.scan");
		waitForScan(context, world, machinePos);

		check(countBuild(world, machinePos) == SIZE * SIZE * SIZE, "Blueprint mode removed blocks");
		check(world.getServer().computeOnServer(server -> machine(server, machinePos).isEmpty()), "Blueprint mode gave free items");
	}

	/** A fresh machine (so there is no cooldown), a solid cube next to it, and a linked remote in the player's hand. */
	private static void prepare(TestSingleplayerContext world, BlockPos machinePos, Block material) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = player(server);
			ServerLevel level = player.level();

			if (level.getBlockEntity(machinePos) instanceof ScannerMachineBlockEntity old) {
				old.clearContent();
			}

			level.setBlockAndUpdate(machinePos, Blocks.AIR.defaultBlockState());
			level.setBlockAndUpdate(machinePos, ModContent.SCANNER_MACHINE.defaultBlockState());

			for (BlockPos pos : buildCells(machinePos)) {
				level.setBlockAndUpdate(pos, material.defaultBlockState());
			}

			ScannerMachineBlockEntity machine = machine(server, machinePos);
			machine.setOwner(player.getUUID());
			check(machine.setCorners(buildPos(machinePos), buildPos(machinePos).offset(SIZE - 1, SIZE - 1, SIZE - 1)) == null, "Region was refused");

			ItemStack remote = new ItemStack(ModContent.SCAN_REMOTE);
			remote.set(ModContent.LINKED_MACHINE, GlobalPos.of(level.dimension(), machinePos));
			player.setItemInHand(InteractionHand.MAIN_HAND, remote);
		});
	}

	private static void openRemote(ClientGameTestContext context, TestSingleplayerContext world) {
		world.getServer().runOnServer(server -> RemoteActions.openScreen(player(server)));
		context.waitForScreen(RemoteScreen.class);
		context.waitTicks(5);
	}

	private static void waitForScan(ClientGameTestContext context, TestSingleplayerContext world, BlockPos machinePos) {
		// Give the button press time to reach the server before checking whether the scan is over.
		context.waitTicks(10);

		for (int i = 0; i < SCAN_TIMEOUT; i++) {
			if (world.getServer().computeOnServer(server -> machine(server, machinePos).progress()) < 0) {
				return;
			}

			context.waitTick();
		}

		throw new AssertionError("The scan never finished");
	}

	private static Block blockFor(ConversionMode mode) {
		return switch (mode) {
			case WEAPONS -> Blocks.IRON_BLOCK;
			case FOOD -> Blocks.GOLD_BLOCK;
			case ARMOURY -> Blocks.DIAMOND_BLOCK;
			case UTILITY -> Blocks.COBBLESTONE;
			case ORE -> Blocks.NETHERITE_BLOCK;
		};
	}

	private static BlockPos buildPos(BlockPos machinePos) {
		return machinePos.offset(2, 0, 2);
	}

	private static List<BlockPos> buildCells(BlockPos machinePos) {
		List<BlockPos> cells = new ArrayList<>();

		for (int i = 0; i < SIZE * SIZE * SIZE; i++) {
			cells.add(buildPos(machinePos).offset(i % SIZE, i / SIZE % SIZE, i / (SIZE * SIZE)));
		}

		return cells;
	}

	private static int countBuild(TestSingleplayerContext world, BlockPos machinePos) {
		return world.getServer().computeOnServer(server -> {
			int count = 0;

			for (BlockPos pos : buildCells(machinePos)) {
				if (!player(server).level().getBlockState(pos).isAir()) {
					count++;
				}
			}

			return count;
		});
	}

	private static List<String> contents(ScannerMachineBlockEntity machine) {
		List<String> result = new ArrayList<>();

		for (int slot = 0; slot < machine.getContainerSize(); slot++) {
			ItemStack stack = machine.getItem(slot);

			if (!stack.isEmpty()) {
				result.add(stack.getCount() + "x " + BuiltInRegistries.ITEM.getKey(stack.getItem()));
			}
		}

		return result;
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().get(0);
	}

	private static ScannerMachineBlockEntity machine(MinecraftServer server, BlockPos pos) {
		if (player(server).level().getBlockEntity(pos) instanceof ScannerMachineBlockEntity machine) {
			return machine;
		}

		throw new AssertionError("There is no Scanner Machine at " + pos);
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
