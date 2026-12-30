package dev.buildtransmuter.test;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import dev.buildtransmuter.BuildTransmuter;
import dev.buildtransmuter.ModContent;
import dev.buildtransmuter.block.ScannerMachineBlockEntity;
import dev.buildtransmuter.core.ConversionMode;
import dev.buildtransmuter.item.RemoteActions;
import dev.buildtransmuter.item.RemoteActions.Action;

/** Runs the commands from README.md exactly as written there. When one changes, change the other too. */
@SuppressWarnings("UnstableApiUsage")
public class ReadmeGameTest implements FabricClientGameTest {
	private static final int RADIUS = 6;

	private record Step(ConversionMode mode, String command) {
	}

	private static final List<Step> STEPS = List.of(
			new Step(ConversionMode.WEAPONS, "fill ~2 ~-1 ~2 ~4 ~4 ~4 iron_block"),
			new Step(ConversionMode.FOOD, "fill ~2 ~-1 ~2 ~6 ~1 ~6 gold_block"),
			new Step(ConversionMode.ARMOURY, "fill ~2 ~-1 ~2 ~5 ~2 ~5 diamond_block"),
			new Step(ConversionMode.UTILITY, "fill ~2 ~-1 ~2 ~6 ~3 ~6 cobblestone hollow"),
			new Step(ConversionMode.ORE, "fill ~2 ~-1 ~2 ~3 ~ ~3 netherite_block")
	);

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getClientLevel().waitForChunksRender();
			asPlayer(world, "give @s buildtransmuter:scanner_machine");
			asPlayer(world, "give @s buildtransmuter:scan_remote");
			context.waitTicks(5);
			check(world.getServer().computeOnServer(server -> has(player(server), "scanner_machine") && has(player(server), "scan_remote")),
					"The give commands did not give both items");

			BlockPos machinePos = world.getServer().computeOnServer(server -> player(server).blockPosition());

			for (Step step : STEPS) {
				world.getServer().runOnServer(server -> placeMachineUnderPlayer(player(server), machinePos));
				asPlayer(world, step.command());
				world.getServer().runOnServer(server -> {
					ServerPlayer player = player(server);
					RemoteActions.perform(player, Action.RADIUS, player.blockPosition(), RADIUS);
					RemoteActions.perform(player, Action.SET_MODE, player.blockPosition(), step.mode().ordinal());
					RemoteActions.perform(player, Action.SCAN, player.blockPosition(), 0);
				});
				context.waitTicks(40);

				List<String> items = world.getServer().computeOnServer(server -> contents(machine(server, machinePos)));
				BuildTransmuter.LOGGER.info("README {}: {}", step.mode().id(), items);
				check(!items.isEmpty(), "The README command for " + step.mode().id() + " gave nothing");
			}
		}
	}

	private static void asPlayer(TestSingleplayerContext world, String command) {
		world.getServer().runCommand("execute as @p at @s run " + command);
	}

	private static void placeMachineUnderPlayer(ServerPlayer player, BlockPos pos) {
		if (player.level().getBlockEntity(pos) instanceof ScannerMachineBlockEntity old) {
			old.clearContent();
		}

		player.level().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		player.level().setBlockAndUpdate(pos, ModContent.SCANNER_MACHINE.defaultBlockState());
		player.teleportTo(player.level(), pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, java.util.Set.of(), 0.0F, 0.0F, true);

		Inventory inventory = player.getInventory();

		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);

			if (stack.getItem() == ModContent.SCAN_REMOTE) {
				inventory.setItem(slot, ItemStack.EMPTY);
			}
		}

		ItemStack remote = new ItemStack(ModContent.SCAN_REMOTE);
		remote.set(ModContent.LINKED_MACHINE, GlobalPos.of(player.level().dimension(), pos));
		player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, remote);
	}

	private static boolean has(ServerPlayer player, String name) {
		Inventory inventory = player.getInventory();

		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			if (BuiltInRegistries.ITEM.getKey(inventory.getItem(slot).getItem()).equals(BuildTransmuter.id(name))) {
				return true;
			}
		}

		return false;
	}

	private static List<String> contents(ScannerMachineBlockEntity machine) {
		List<String> result = new ArrayList<>();

		for (int slot = 0; slot < machine.getContainerSize(); slot++) {
			ItemStack stack = machine.getItem(slot);

			if (!stack.isEmpty()) {
				result.add(stack.getCount() + " " + stack.getHoverName().getString());
			}
		}

		return result;
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().get(0);
	}

	private static ScannerMachineBlockEntity machine(MinecraftServer server, BlockPos pos) {
		return (ScannerMachineBlockEntity) player(server).level().getBlockEntity(pos);
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
