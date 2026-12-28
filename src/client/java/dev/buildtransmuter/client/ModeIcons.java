package dev.buildtransmuter.client;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.buildtransmuter.core.ConversionMode;

final class ModeIcons {
	private ModeIcons() {
	}

	static ItemStack create(ConversionMode mode) {
		return new ItemStack(switch (mode) {
			case WEAPONS -> Items.IRON_SWORD;
			case FOOD -> Items.COOKED_BEEF;
			case ARMOURY -> Items.IRON_CHESTPLATE;
			case UTILITY -> Items.ENDER_PEARL;
			case ORE -> Items.RAW_GOLD;
		});
	}
}
