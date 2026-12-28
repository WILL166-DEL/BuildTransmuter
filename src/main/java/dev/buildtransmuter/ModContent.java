package dev.buildtransmuter;

import java.util.function.Function;

import net.minecraft.core.GlobalPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;

import dev.buildtransmuter.block.ScannerMachineBlock;
import dev.buildtransmuter.block.ScannerMachineBlockEntity;
import dev.buildtransmuter.item.ScanRemoteItem;
import dev.buildtransmuter.menu.ScannerMachineMenu;

/** Every block, item, block entity, menu and data component the mod registers. */
public final class ModContent {
	/** Which machine a Scan Remote is bound to. */
	public static final DataComponentType<GlobalPos> LINKED_MACHINE = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			BuildTransmuter.id("linked_machine"),
			DataComponentType.<GlobalPos>builder().persistent(GlobalPos.CODEC).networkSynchronized(GlobalPos.STREAM_CODEC).build()
	);

	public static final Block SCANNER_MACHINE = registerBlock("scanner_machine", ScannerMachineBlock::new,
			BlockBehaviour.Properties.of()
					.strength(4.0F, 1200.0F)
					.requiresCorrectToolForDrops()
					.sound(SoundType.METAL)
					.lightLevel(state -> state.getValue(ScannerMachineBlock.LIT) ? 12 : 3));

	public static final Item SCAN_REMOTE = registerItem("scan_remote", ScanRemoteItem::new, new Item.Properties().stacksTo(1));

	public static final BlockEntityType<ScannerMachineBlockEntity> SCANNER_MACHINE_ENTITY = Registry.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE,
			BuildTransmuter.id("scanner_machine"),
			FabricBlockEntityTypeBuilder.<ScannerMachineBlockEntity>create(ScannerMachineBlockEntity::new, SCANNER_MACHINE).build()
	);

	public static final MenuType<ScannerMachineMenu> SCANNER_MACHINE_MENU = Registry.register(
			BuiltInRegistries.MENU,
			BuildTransmuter.id("scanner_machine"),
			new MenuType<ScannerMachineMenu>(ScannerMachineMenu::new, FeatureFlagSet.of())
	);

	private ModContent() {
	}

	public static void initialize() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> {
			output.accept(SCANNER_MACHINE.asItem());
			output.accept(SCAN_REMOTE);
		});
	}

	private static Block registerBlock(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties) {
		ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, BuildTransmuter.id(name));
		ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, BuildTransmuter.id(name));
		Block block = Registry.register(BuiltInRegistries.BLOCK, blockKey, factory.apply(properties.setId(blockKey)));

		Registry.register(BuiltInRegistries.ITEM, itemKey, new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix()));
		return block;
	}

	private static Item registerItem(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, BuildTransmuter.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}
}
