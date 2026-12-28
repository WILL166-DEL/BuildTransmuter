package dev.buildtransmuter.net;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import dev.buildtransmuter.block.ScannerMachineBlockEntity;
import dev.buildtransmuter.item.RemoteActions;

public final class ModNetworking {
	private static final int SYNC_INTERVAL = 4;

	/** Last state sent to each player, so nothing is sent while nothing changes. */
	private static final Map<ServerPlayer, MachineStatePayload> LAST_SENT = new WeakHashMap<>();

	private ModNetworking() {
	}

	public static void initialize() {
		PayloadTypeRegistry.serverboundPlay().register(RemoteActionPayload.TYPE, RemoteActionPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(MachineStatePayload.TYPE, MachineStatePayload.CODEC);

		ServerPlayNetworking.registerGlobalReceiver(RemoteActionPayload.TYPE, (payload, context) -> {
			RemoteActions.Action action = RemoteActions.Action.byIndex(payload.action());

			if (action != null) {
				RemoteActions.perform(context.player(), action, context.player().blockPosition(), payload.value());
			}
		});

		ServerTickEvents.END_SERVER_TICK.register(ModNetworking::syncHeldRemotes);
	}

	private static void syncHeldRemotes(MinecraftServer server) {
		if (server.getTickCount() % SYNC_INTERVAL != 0) {
			return;
		}

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			ScannerMachineBlockEntity machine = RemoteActions.findMachine(player, false);

			if (machine == null) {
				LAST_SENT.remove(player);
				continue;
			}

			MachineStatePayload state = MachineStatePayload.of(machine, false);

			if (!state.equals(LAST_SENT.put(player, state))) {
				ServerPlayNetworking.send(player, state);
			}
		}
	}
}
