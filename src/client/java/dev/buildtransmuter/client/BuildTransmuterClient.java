package dev.buildtransmuter.client;

import com.mojang.blaze3d.platform.InputConstants;
import org.jspecify.annotations.Nullable;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.client.player.ClientHotbarScrollEvents;

import dev.buildtransmuter.BuildTransmuter;
import dev.buildtransmuter.ModContent;
import dev.buildtransmuter.item.RemoteActions;
import dev.buildtransmuter.item.ScanRemoteItem;
import dev.buildtransmuter.net.MachineStatePayload;
import dev.buildtransmuter.net.RemoteActionPayload;

public class BuildTransmuterClient implements ClientModInitializer {
	private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(BuildTransmuter.id("controls"));

	private static @Nullable MachineStatePayload machineState;
	private static boolean previewEnabled = true;

	private final KeyMapping modeKey = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.buildtransmuter.next_mode", InputConstants.Type.KEYSYM, InputConstants.KEY_V, CATEGORY));
	private final KeyMapping scanKey = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.buildtransmuter.scan", InputConstants.Type.KEYSYM, InputConstants.KEY_N, CATEGORY));

	@Override
	public void onInitializeClient() {
		MenuScreens.register(ModContent.SCANNER_MACHINE_MENU, ScannerMachineScreen::new);

		ClientPlayNetworking.registerGlobalReceiver(MachineStatePayload.TYPE, (payload, context) -> {
			machineState = payload;

			if (payload.openScreen()) {
				context.client().setScreen(new RemoteScreen());
			}
		});

		ClientTickEvents.END_CLIENT_TICK.register(this::handleKeys);

		// Sneak + scroll with the remote in the main hand changes mode instead of the hotbar slot.
		ClientHotbarScrollEvents.ALLOW.register((inventory, currentSlot, newSlot, xOffset, yOffset) -> {
			Player player = inventory.player;

			if (yOffset != 0 && player.isShiftKeyDown() && player.getMainHandItem().getItem() instanceof ScanRemoteItem) {
				send(RemoteActions.Action.CYCLE_MODE, yOffset > 0 ? -1 : 1);
				return false;
			}

			return true;
		});

		LevelRenderEvents.BEFORE_TRANSLUCENT_TERRAIN.register(RegionPreviewRenderer::render);
	}

	private void handleKeys(Minecraft client) {
		boolean holding = client.player != null && !ScanRemoteItem.findHeld(client.player).isEmpty();

		while (this.modeKey.consumeClick()) {
			if (holding) {
				send(RemoteActions.Action.CYCLE_MODE, 1);
			}
		}

		while (this.scanKey.consumeClick()) {
			if (holding) {
				send(RemoteActions.Action.SCAN, 0);
			}
		}
	}

	static void send(RemoteActions.Action action, int value) {
		ClientPlayNetworking.send(RemoteActionPayload.of(action, value));
	}

	/** The state of the machine linked to the held remote, or null when there is none or it is not known yet. */
	static @Nullable MachineStatePayload heldMachineState() {
		Minecraft client = Minecraft.getInstance();

		if (client.player == null || client.level == null || machineState == null) {
			return null;
		}

		ItemStack remote = ScanRemoteItem.findHeld(client.player);
		boolean matches = machineState.machine().equals(ScanRemoteItem.linkedMachine(remote))
				&& machineState.machine().dimension().equals(client.level.dimension());
		return matches ? machineState : null;
	}

	static boolean isPreviewEnabled() {
		return previewEnabled;
	}

	static void togglePreview() {
		previewEnabled = !previewEnabled;
	}
}
