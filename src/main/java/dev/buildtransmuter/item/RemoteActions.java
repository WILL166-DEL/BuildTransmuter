package dev.buildtransmuter.item;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import dev.buildtransmuter.BuildTransmuter;
import dev.buildtransmuter.block.ScanRegion;
import dev.buildtransmuter.block.ScannerMachineBlockEntity;
import dev.buildtransmuter.core.ConversionMode;
import dev.buildtransmuter.net.MachineStatePayload;

/**
 * Everything a remote can do, run on the server. The machine is always looked up from the remote the player
 * is really holding, so a modified client cannot control a machine it is not linked to.
 */
public final class RemoteActions {
	public enum Action {
		/** value = mode index */
		SET_MODE,
		/** value = +1 or -1 */
		CYCLE_MODE,
		CORNER_1,
		CORNER_2,
		/** value = radius around the machine */
		RADIUS,
		/** value = blocks to add to (or take off) the top */
		MOVE_TOP,
		/** value = blocks to add to (or take off) the bottom */
		MOVE_BOTTOM,
		CLEAR_REGION,
		TOGGLE_CONSUME,
		SCAN;

		private static final Action[] VALUES = values();

		public static @Nullable Action byIndex(int index) {
			return index >= 0 && index < VALUES.length ? VALUES[index] : null;
		}
	}

	private RemoteActions() {
	}

	public static void openScreen(ServerPlayer player) {
		ScannerMachineBlockEntity machine = findMachine(player, true);

		if (machine != null) {
			ServerPlayNetworking.send(player, MachineStatePayload.of(machine, true));
		}
	}

	/** @param pos used by the corner actions only */
	public static void perform(ServerPlayer player, Action action, BlockPos pos, int value) {
		ScannerMachineBlockEntity machine = findMachine(player, true);

		if (machine == null) {
			return;
		}

		switch (action) {
			case SET_MODE -> setMode(player, machine, ConversionMode.byIndex(value));
			case CYCLE_MODE -> setMode(player, machine, machine.mode().cycle(Integer.signum(value)));
			case CORNER_1 -> {
				if (setCorners(player, machine, pos, machine.corner2())) {
					player.sendOverlayMessage(Component.translatable("message.buildtransmuter.corner", 1, pos.getX(), pos.getY(), pos.getZ()));
				}
			}
			case CORNER_2 -> {
				if (setCorners(player, machine, machine.corner1(), pos)) {
					player.sendOverlayMessage(Component.translatable("message.buildtransmuter.corner", 2, pos.getX(), pos.getY(), pos.getZ()));
				}
			}
			case RADIUS -> {
				// Starts level with the machine, so the floor it stands on is not part of the scan.
				int radius = Math.clamp(value, 1, BuildTransmuter.config().maxRadius);
				BlockPos center = machine.getBlockPos();
				setCorners(player, machine, center.offset(-radius, 0, -radius), center.offset(radius, 2 * radius, radius));
			}
			case MOVE_TOP -> moveEdge(player, machine, 0, Integer.signum(value));
			case MOVE_BOTTOM -> moveEdge(player, machine, Integer.signum(value), 0);
			case CLEAR_REGION -> machine.setCorners(null, null);
			case TOGGLE_CONSUME -> machine.setConsume(!machine.consumesBuild());
			case SCAN -> machine.startScan(player);
		}
	}

	private static void setMode(ServerPlayer player, ScannerMachineBlockEntity machine, ConversionMode mode) {
		machine.setMode(mode);
		player.sendOverlayMessage(Component.translatable("message.buildtransmuter.mode", Component.translatable(mode.translationKey())));
	}

	private static boolean setCorners(ServerPlayer player, ScannerMachineBlockEntity machine, @Nullable BlockPos first, @Nullable BlockPos second) {
		Component error = machine.setCorners(first, second);

		if (error != null) {
			player.sendOverlayMessage(error);
		}

		return error == null;
	}

	private static void moveEdge(ServerPlayer player, ScannerMachineBlockEntity machine, int growDown, int growUp) {
		ScanRegion region = machine.region();

		if (region == null) {
			player.sendOverlayMessage(Component.translatable("message.buildtransmuter.no_region"));
			return;
		}

		BlockPos min = region.min().below(growDown);
		BlockPos max = region.max().above(growUp);

		if (min.getY() <= max.getY()) {
			setCorners(player, machine, min, max);
		}
	}

	/** Finds the machine linked to the held remote and checks dimension, range, chunk and access. */
	public static @Nullable ScannerMachineBlockEntity findMachine(ServerPlayer player, boolean explain) {
		GlobalPos link = ScanRemoteItem.linkedMachine(ScanRemoteItem.findHeld(player));

		if (link == null) {
			return fail(player, explain, Component.translatable("message.buildtransmuter.not_linked"));
		}

		int range = BuildTransmuter.config().remoteRange;

		if (!link.dimension().equals(player.level().dimension()) || link.pos().distSqr(player.blockPosition()) > (double) range * range) {
			return fail(player, explain, Component.translatable("message.buildtransmuter.out_of_range", range));
		}

		if (!player.level().hasChunkAt(link.pos())) {
			return fail(player, explain, Component.translatable("message.buildtransmuter.unloaded"));
		}

		if (!(player.level().getBlockEntity(link.pos()) instanceof ScannerMachineBlockEntity machine)) {
			return fail(player, explain, Component.translatable("message.buildtransmuter.machine_gone"));
		}

		if (!machine.mayUse(player)) {
			return fail(player, explain, Component.translatable("message.buildtransmuter.not_owner"));
		}

		return machine;
	}

	private static @Nullable ScannerMachineBlockEntity fail(ServerPlayer player, boolean explain, Component reason) {
		if (explain) {
			player.sendOverlayMessage(reason);
		}

		return null;
	}
}
