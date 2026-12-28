package dev.buildtransmuter.item;

import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import dev.buildtransmuter.ModContent;
import dev.buildtransmuter.block.ScannerMachineBlockEntity;

/**
 * <ul>
 *   <li>Sneak + use on a Scanner Machine: bind</li>
 *   <li>Use on a block: corner 1; sneak + use on a block: corner 2</li>
 *   <li>Use in the air: open the remote; sneak + use in the air: scan</li>
 *   <li>Sneak + scroll, or the mode key: next or previous mode (handled on the client)</li>
 * </ul>
 */
public class ScanRemoteItem extends Item {
	public ScanRemoteItem(Properties properties) {
		super(properties);
	}

	/** The remote in either hand, main hand first. */
	public static ItemStack findHeld(Player player) {
		if (player.getMainHandItem().getItem() instanceof ScanRemoteItem) {
			return player.getMainHandItem();
		}

		return player.getOffhandItem().getItem() instanceof ScanRemoteItem ? player.getOffhandItem() : ItemStack.EMPTY;
	}

	public static @Nullable GlobalPos linkedMachine(ItemStack stack) {
		return stack.get(ModContent.LINKED_MACHINE);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (!(context.getPlayer() instanceof ServerPlayer player)) {
			return InteractionResult.SUCCESS;
		}

		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();

		if (level.getBlockEntity(pos) instanceof ScannerMachineBlockEntity machine) {
			if (machine.mayUse(player)) {
				context.getItemInHand().set(ModContent.LINKED_MACHINE, GlobalPos.of(level.dimension(), pos.immutable()));
				player.sendOverlayMessage(Component.translatable("message.buildtransmuter.linked", pos.getX(), pos.getY(), pos.getZ()));
			} else {
				player.sendOverlayMessage(Component.translatable("message.buildtransmuter.not_owner"));
			}
		} else {
			RemoteActions.perform(player, player.isShiftKeyDown() ? RemoteActions.Action.CORNER_2 : RemoteActions.Action.CORNER_1, pos, 0);
		}

		return InteractionResult.SUCCESS;
	}

	@Override
	public InteractionResult use(Level level, Player user, InteractionHand hand) {
		if (user instanceof ServerPlayer player) {
			if (player.isShiftKeyDown()) {
				RemoteActions.perform(player, RemoteActions.Action.SCAN, player.blockPosition(), 0);
			} else {
				RemoteActions.openScreen(player);
			}
		}

		return InteractionResult.SUCCESS;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		GlobalPos link = linkedMachine(stack);

		if (link == null) {
			lines.accept(Component.translatable("tooltip.buildtransmuter.unlinked").withStyle(ChatFormatting.GRAY));
		} else {
			BlockPos pos = link.pos();
			lines.accept(Component.translatable("tooltip.buildtransmuter.linked", pos.getX(), pos.getY(), pos.getZ()).withStyle(ChatFormatting.AQUA));
			lines.accept(Component.translatable("tooltip.buildtransmuter.controls").withStyle(ChatFormatting.GRAY));
		}
	}
}
