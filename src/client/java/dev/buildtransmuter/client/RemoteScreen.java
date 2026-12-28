package dev.buildtransmuter.client;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import dev.buildtransmuter.block.ScanRegion;
import dev.buildtransmuter.core.ConversionMode;
import dev.buildtransmuter.item.RemoteActions.Action;
import dev.buildtransmuter.net.MachineStatePayload;

/** The remote's screen: a wheel of modes on the left, region and scan controls on the right. */
public class RemoteScreen extends Screen {
	private static final int WHEEL_RADIUS_X = 54;
	private static final int WHEEL_RADIUS_Y = 60;
	private static final int MODE_WIDTH = 52;
	private static final int PANEL_WIDTH = 144;
	private static final int ROW = 22;

	private final Map<ConversionMode, ItemStack> icons = new EnumMap<>(ConversionMode.class);
	private final Map<ConversionMode, Button> modeButtons = new EnumMap<>(ConversionMode.class);
	private Button consumeButton;
	private Button previewButton;
	private Button scanButton;
	private int radius = 5;
	private int wheelX;
	private int wheelY;
	private int panelX;
	private int panelY;

	public RemoteScreen() {
		super(Component.translatable("screen.buildtransmuter.remote"));

		for (ConversionMode mode : ConversionMode.values()) {
			this.icons.put(mode, ModeIcons.create(mode));
		}
	}

	@Override
	protected void init() {
		this.wheelX = this.width / 2 - 76;
		this.wheelY = this.height / 2;
		this.panelX = this.width / 2 + 10;
		this.panelY = this.height / 2 - 78;

		ConversionMode[] modes = ConversionMode.values();

		for (int i = 0; i < modes.length; i++) {
			ConversionMode mode = modes[i];
			double angle = Math.toRadians(-90 + i * 360.0 / modes.length);
			int x = this.wheelX + (int) Math.round(Math.cos(angle) * WHEEL_RADIUS_X);
			int y = this.wheelY + (int) Math.round(Math.sin(angle) * WHEEL_RADIUS_Y);

			this.modeButtons.put(mode, this.addRenderableWidget(Button
					.builder(Component.translatable(mode.translationKey()), button -> BuildTransmuterClient.send(Action.SET_MODE, mode.ordinal()))
					.bounds(x - MODE_WIDTH / 2, y - 2, MODE_WIDTH, 18)
					.tooltip(Tooltip.create(Component.translatable(mode.translationKey() + ".description")))
					.build()));
		}

		int half = PANEL_WIDTH / 2 - 1;
		this.action(0, 0, half, "corner1", Action.CORNER_1, 0);
		this.action(0, half + 2, half, "corner2", Action.CORNER_2, 0);

		this.button(1, 0, half, "radius_down", () -> this.changeRadius(-1));
		this.button(1, half + 2, half, "radius_up", () -> this.changeRadius(1));

		this.action(2, 0, half, "top_down", Action.MOVE_TOP, -1);
		this.action(2, half + 2, half, "top_up", Action.MOVE_TOP, 1);
		this.action(3, 0, half, "bottom_up", Action.MOVE_BOTTOM, -1);
		this.action(3, half + 2, half, "bottom_down", Action.MOVE_BOTTOM, 1);

		this.previewButton = this.button(4, 0, half, "preview_on", BuildTransmuterClient::togglePreview);
		this.action(4, half + 2, half, "clear", Action.CLEAR_REGION, 0);

		this.consumeButton = this.action(5, 0, PANEL_WIDTH, "consume_on", Action.TOGGLE_CONSUME, 0);
		this.scanButton = this.button(6, 0, PANEL_WIDTH, "scan", () -> {
			BuildTransmuterClient.send(Action.SCAN, 0);
			this.onClose();
		});

		this.refresh();
	}

	private void changeRadius(int step) {
		this.radius = Math.clamp(this.radius + step, 1, 64);
		BuildTransmuterClient.send(Action.RADIUS, this.radius);
	}

	private Button action(int row, int offset, int width, String key, Action action, int value) {
		return this.button(row, offset, width, key, () -> BuildTransmuterClient.send(action, value));
	}

	private Button button(int row, int offset, int width, String key, Runnable onPress) {
		return this.addRenderableWidget(Button
				.builder(Component.translatable("screen.buildtransmuter." + key), button -> onPress.run())
				.bounds(this.panelX + offset, this.panelY + 14 + row * ROW, width, 20)
				.build());
	}

	@Override
	public void tick() {
		super.tick();
		this.refresh();
	}

	/** Button labels follow the machine, so they are right even if someone else changes it. */
	private void refresh() {
		MachineStatePayload state = BuildTransmuterClient.heldMachineState();
		boolean known = state != null;

		this.modeButtons.forEach((mode, button) -> button.active = known && state.mode() != mode.ordinal());
		this.consumeButton.setMessage(Component.translatable("screen.buildtransmuter." + (known && !state.consume() ? "consume_off" : "consume_on")));
		this.previewButton.setMessage(Component.translatable("screen.buildtransmuter." + (BuildTransmuterClient.isPreviewEnabled() ? "preview_on" : "preview_off")));
		this.scanButton.active = known && state.progress() < 0 && state.corner1().isPresent() && state.corner2().isPresent();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractRenderState(graphics, mouseX, mouseY, delta);

		MachineStatePayload state = BuildTransmuterClient.heldMachineState();

		this.modeButtons.forEach((mode, button) -> {
			graphics.item(this.icons.get(mode), button.getX() + MODE_WIDTH / 2 - 8, button.getY() - 18);

			if (state != null && state.mode() == mode.ordinal()) {
				graphics.outline(button.getX() - 2, button.getY() - 20, MODE_WIDTH + 4, 40, mode.color());
			}
		});

		this.centered(graphics, this.title, this.width / 2, this.panelY - 8, 0xFFFFFFFF);
		this.centered(graphics, this.regionText(state), this.panelX + PANEL_WIDTH / 2, this.panelY + 3, 0xFFB8C4D0);
	}

	private Component regionText(MachineStatePayload state) {
		if (state == null) {
			return Component.translatable("screen.buildtransmuter.no_machine");
		}

		if (state.corner1().isEmpty() || state.corner2().isEmpty()) {
			return Component.translatable("screen.buildtransmuter.no_region");
		}

		ScanRegion region = ScanRegion.between(state.corner1().get(), state.corner2().get());
		return Component.translatable("screen.buildtransmuter.region", region.sizeX(), region.sizeY(), region.sizeZ());
	}

	private void centered(GuiGraphicsExtractor graphics, Component text, int x, int y, int color) {
		graphics.text(this.font, text, x - this.font.width(text) / 2, y, color, true);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
