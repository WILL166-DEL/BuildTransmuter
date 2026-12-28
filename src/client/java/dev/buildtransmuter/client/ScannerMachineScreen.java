package dev.buildtransmuter.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

import dev.buildtransmuter.BuildTransmuter;
import dev.buildtransmuter.core.ConversionMode;
import dev.buildtransmuter.menu.ScannerMachineMenu;

public class ScannerMachineScreen extends AbstractContainerScreen<ScannerMachineMenu> {
	private static final Identifier TEXTURE = BuildTransmuter.id("textures/gui/scanner_machine.png");
	private static final int BAR_X = 92;
	private static final int BAR_Y = 46;
	private static final int BAR_WIDTH = 76;

	private Button modeButton;
	private Button consumeButton;
	private Button scanButton;

	public ScannerMachineScreen(ScannerMachineMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
	}

	@Override
	protected void init() {
		super.init();
		this.modeButton = this.menuButton(8, 17, 82, ScannerMachineMenu.BUTTON_NEXT_MODE);
		this.scanButton = this.menuButton(92, 17, 76, ScannerMachineMenu.BUTTON_SCAN);
		this.consumeButton = this.menuButton(8, 35, 82, ScannerMachineMenu.BUTTON_CONSUME);
		this.refresh();
	}

	private Button menuButton(int x, int y, int width, int id) {
		return this.addRenderableWidget(Button
				.builder(Component.empty(), button -> this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, id))
				.bounds(this.leftPos + x, this.topPos + y, width, 16)
				.build());
	}

	@Override
	protected void containerTick() {
		super.containerTick();
		this.refresh();
	}

	private void refresh() {
		int cooldown = this.menu.data(ScannerMachineMenu.DATA_COOLDOWN);
		int progress = this.menu.data(ScannerMachineMenu.DATA_PROGRESS);

		this.modeButton.setMessage(Component.translatable(this.mode().translationKey()));
		this.consumeButton.setMessage(Component.translatable(this.menu.data(ScannerMachineMenu.DATA_CONSUME) == 1
				? "screen.buildtransmuter.consume_short"
				: "screen.buildtransmuter.blueprint_short"));
		this.scanButton.active = progress < 0 && cooldown == 0 && this.menu.data(ScannerMachineMenu.DATA_SIZE_X) > 0;

		if (progress >= 0) {
			this.scanButton.setMessage(Component.literal(progress + "%"));
		} else if (cooldown > 0) {
			this.scanButton.setMessage(Component.translatable("screen.buildtransmuter.seconds", cooldown));
		} else {
			this.scanButton.setMessage(Component.translatable("screen.buildtransmuter.scan"));
		}
	}

	private ConversionMode mode() {
		return ConversionMode.byIndex(this.menu.data(ScannerMachineMenu.DATA_MODE));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractBackground(graphics, mouseX, mouseY, delta);
		graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, this.leftPos, this.topPos, 0.0F, 0.0F, this.imageWidth, this.imageHeight, 256, 256);

		int progress = this.menu.data(ScannerMachineMenu.DATA_PROGRESS);

		if (progress > 0) {
			int x = this.leftPos + BAR_X;
			int y = this.topPos + BAR_Y;
			graphics.fill(x, y, x + BAR_WIDTH * progress / 100, y + 4, this.mode().color());
		}
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		super.extractLabels(graphics, mouseX, mouseY);

		int sizeX = this.menu.data(ScannerMachineMenu.DATA_SIZE_X);
		Component size = sizeX == 0
				? Component.translatable("screen.buildtransmuter.no_region")
				: Component.literal(sizeX + " x " + this.menu.data(ScannerMachineMenu.DATA_SIZE_Y) + " x " + this.menu.data(ScannerMachineMenu.DATA_SIZE_Z));
		graphics.text(this.font, size, BAR_X, 36, 0xFF404040, false);
	}
}
