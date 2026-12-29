package dev.buildtransmuter.deathmatch;

import java.util.List;

import it.unimi.dsi.fastutil.ints.IntList;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.phys.Vec3;

/** Messages, titles, sounds and fireworks for every player online. */
final class Announcer {
	private final MinecraftServer server;

	Announcer(MinecraftServer server) {
		this.server = server;
	}

	void chat(Component message) {
		this.server.getPlayerList().getPlayers().forEach(player -> player.sendSystemMessage(message));
	}

	void title(Component title, Component subtitle, int stayTicks) {
		for (ServerPlayer player : this.server.getPlayerList().getPlayers()) {
			player.connection.send(new ClientboundSetTitlesAnimationPacket(4, stayTicks, 8));
			player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
			player.connection.send(new ClientboundSetTitleTextPacket(title));
		}
	}

	/** Full volume for everyone, wherever they are. */
	void sound(SoundEvent sound, float volume, float pitch) {
		for (ServerPlayer player : this.server.getPlayerList().getPlayers()) {
			player.connection.send(new ClientboundSoundPacket(Holder.direct(sound), SoundSource.MASTER,
					player.getX(), player.getY(), player.getZ(), volume, pitch, player.level().getRandom().nextLong()));
		}
	}

	static void firework(ServerLevel level, Vec3 pos) {
		ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
		rocket.set(DataComponents.FIREWORKS, new Fireworks(1, List.of(new FireworkExplosion(
				FireworkExplosion.Shape.LARGE_BALL, IntList.of(0xFFD83D, 0xE5484D), IntList.of(0xFFFFFF), true, true))));
		level.addFreshEntity(new FireworkRocketEntity(level, pos.x, pos.y, pos.z, rocket));
	}
}
