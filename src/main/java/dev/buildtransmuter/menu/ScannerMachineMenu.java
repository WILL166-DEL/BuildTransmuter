package dev.buildtransmuter.menu;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import dev.buildtransmuter.ModContent;
import dev.buildtransmuter.block.ScannerMachineBlockEntity;

public class ScannerMachineMenu extends AbstractContainerMenu {
	public static final int DATA_MODE = 0;
	public static final int DATA_CONSUME = 1;
	public static final int DATA_PROGRESS = 2;
	public static final int DATA_SIZE_X = 3;
	public static final int DATA_SIZE_Y = 4;
	public static final int DATA_SIZE_Z = 5;
	public static final int DATA_COOLDOWN = 6;
	public static final int DATA_COUNT = 7;

	public static final int BUTTON_NEXT_MODE = 0;
	public static final int BUTTON_CONSUME = 1;
	public static final int BUTTON_SCAN = 2;

	private static final int OUTPUT_END = ScannerMachineBlockEntity.OUTPUT_SLOTS;
	private static final int INVENTORY_END = OUTPUT_END + Inventory.INVENTORY_SIZE;

	private final Container container;
	private final ContainerData data;

	/** Client side: the real contents arrive from the server. */
	public ScannerMachineMenu(int containerId, Inventory inventory) {
		this(containerId, inventory, new SimpleContainer(ScannerMachineBlockEntity.OUTPUT_SLOTS), new SimpleContainerData(DATA_COUNT));
	}

	public ScannerMachineMenu(int containerId, Inventory inventory, Container container, ContainerData data) {
		super(ModContent.SCANNER_MACHINE_MENU, containerId);
		checkContainerSize(container, ScannerMachineBlockEntity.OUTPUT_SLOTS);
		checkContainerDataCount(data, DATA_COUNT);
		this.container = container;
		this.data = data;

		for (int i = 0; i < ScannerMachineBlockEntity.OUTPUT_SLOTS; i++) {
			this.addSlot(new Slot(container, i, 8 + i * 18, 54) {
				@Override
				public boolean mayPlace(ItemStack stack) {
					return false;
				}
			});
		}

		this.addStandardInventorySlots(inventory, 8, 84);
		this.addDataSlots(data);
	}

	public int data(int index) {
		return this.data.get(index);
	}

	@Override
	public boolean clickMenuButton(Player player, int button) {
		if (!(player instanceof ServerPlayer serverPlayer)
				|| !(this.container instanceof ScannerMachineBlockEntity machine)
				|| !machine.mayUse(serverPlayer)) {
			return false;
		}

		switch (button) {
			case BUTTON_NEXT_MODE -> machine.setMode(machine.mode().cycle(1));
			case BUTTON_CONSUME -> machine.setConsume(!machine.consumesBuild());
			case BUTTON_SCAN -> machine.startScan(serverPlayer);
			default -> {
				return false;
			}
		}

		return true;
	}

	@Override
	public ItemStack quickMoveStack(Player player, int slotIndex) {
		Slot slot = this.slots.get(slotIndex);

		// Items only ever move out of the machine.
		if (!slot.hasItem() || slotIndex >= OUTPUT_END) {
			return ItemStack.EMPTY;
		}

		ItemStack stack = slot.getItem();
		ItemStack before = stack.copy();

		if (!this.moveItemStackTo(stack, OUTPUT_END, INVENTORY_END, true)) {
			return ItemStack.EMPTY;
		}

		if (stack.isEmpty()) {
			slot.setByPlayer(ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}

		return before;
	}

	@Override
	public boolean stillValid(Player player) {
		return this.container.stillValid(player);
	}
}
