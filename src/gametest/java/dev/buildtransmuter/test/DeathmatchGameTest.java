package dev.buildtransmuter.test;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;

import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import dev.buildtransmuter.BuildTransmuter;
import dev.buildtransmuter.config.ModConfig;
import dev.buildtransmuter.deathmatch.Arena;
import dev.buildtransmuter.deathmatch.Deathmatch;
import dev.buildtransmuter.deathmatch.Deathmatch.Phase;

/** Plays a whole deathmatch with the real player and two bots, then a second one alone. */
@SuppressWarnings("UnstableApiUsage")
public class DeathmatchGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		ModConfig config = BuildTransmuter.config();
		check(config.deathmatchMinutes == 30, "The default is not 30 minutes");
		config.arenaGraceSeconds = 3;
		config.arenaShrinkSeconds = 20;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getClientLevel().waitForChunksRender();
			timerCountsDown(context, world);
			matchWithThree(context, world);
			soloMatch(context, world);
		}
	}

	private static void timerCountsDown(ClientGameTestContext context, TestSingleplayerContext world) {
		int before = on(world, server -> match().secondsLeft());
		check(before > 29 * 60 && before <= 30 * 60, "A new world starts with " + before + " seconds on the timer");
		context.waitTicks(45);
		check(on(world, server -> match().secondsLeft()) < before, "The timer does not count down");
	}

	private static void matchWithThree(ClientGameTestContext context, TestSingleplayerContext world) {
		UUID me = on(world, server -> server.getPlayerList().getPlayers().get(0).getUUID());
		UUID first = on(world, server -> addBot(server, "BotOne"));
		UUID second = on(world, server -> addBot(server, "BotTwo"));
		BlockPos home = on(world, server -> player(server, me).blockPosition());
		GameType homeMode = on(world, server -> player(server, me).gameMode.getGameModeForPlayer());
		double overworldBorder = on(world, server -> server.overworld().getWorldBorder().getSize());

		on(world, server -> {
			match().setSecondsLeft(8);
			return true;
		});
		context.waitTicks(70);
		context.takeScreenshot("deathmatch_countdown");
		waitFor(context, world, "the match to start", 300, server -> match().phase() == Phase.GRACE);

		for (UUID id : List.of(me, first, second)) {
			check(on(world, server -> player(server, id).level().dimension() == Arena.DIMENSION), "A player was not moved to the arena");
			check(on(world, server -> player(server, id).gameMode.getGameModeForPlayer() == GameType.ADVENTURE), "A fighter is not in adventure mode");
		}

		on(world, server -> {
			ready(player(server, first));
			ready(player(server, second));
			return true;
		});
		check(!on(world, server -> hurt(player(server, first), 5.0F)), "Fighters can be hurt before the fight starts");
		world.getClientLevel().waitForChunksRender();
		context.takeScreenshot("deathmatch_arena");

		waitFor(context, world, "the fight to start", 200, server -> match().phase() == Phase.FIGHT);
		double startSize = on(world, server -> match().arena().borderSize());
		check(startSize > 90, "The border starts at " + startSize);
		context.waitTicks(60);
		double laterSize = on(world, server -> match().arena().borderSize());
		check(laterSize < startSize - 5, "The border did not close in: " + startSize + " to " + laterSize);
		check(on(world, server -> server.overworld().getWorldBorder().getSize()) == overworldBorder, "The main world's border moved too");
		BuildTransmuter.LOGGER.info("RESULT border {} -> {} after 3 seconds", startSize, laterSize);

		// Look outwards from the edge to see the border itself.
		on(world, server -> {
			double edge = match().arena().borderSize() / 2 - 8;
			ServerPlayer player = player(server, me);
			player.teleportTo(player.level(), edge, match().arena().center().y + 6, 0.5, java.util.Set.of(), -90.0F, 0.0F, true);
			return true;
		});
		context.waitTicks(15);
		context.takeScreenshot("deathmatch_border");
		on(world, server -> {
			ServerPlayer player = player(server, me);
			double stage = match().arena().center().y;
			player.teleportTo(player.level(), 0.5, stage, 0.5, java.util.Set.of(), 0.0F, 0.0F, true);
			// One bot is left outside the border, the other stands in the middle.
			ServerPlayer outside = player(server, first);
			outside.teleportTo(outside.level(), 42.5, stage - 1, 0.5, java.util.Set.of(), 0.0F, 0.0F, true);
			ServerPlayer inside = player(server, second);
			inside.teleportTo(inside.level(), 2.5, stage, 0.5, java.util.Set.of(), 0.0F, 0.0F, true);
			ready(outside);
			ready(inside);
			return true;
		});
		waitFor(context, world, "the border to beat the bot outside", 300, server -> !match().isFighting(player(server, first)));
		check(on(world, server -> player(server, first).isSpectator() && player(server, first).isAlive()), "A beaten player is not spectating");
		check(on(world, server -> match().phase() == Phase.FIGHT && match().fightersLeft() == 2), "The match ended too early");

		on(world, server -> hurt(player(server, second), 1000.0F));
		waitFor(context, world, "a winner", 40, server -> match().phase() == Phase.VICTORY);
		check(on(world, server -> match().isFighting(player(server, me))), "The last player standing did not win");
		context.waitTicks(20);
		context.takeScreenshot("deathmatch_winner");

		waitFor(context, world, "the match to end", 300, server -> match().phase() == Phase.WAITING);
		check(on(world, server -> player(server, me).level().dimension() == Level.OVERWORLD), "The winner was not sent home");
		BlockPos now = on(world, server -> player(server, me).blockPosition());
		check(now.closerThan(home, 3.0), "The winner came back to " + now + " instead of " + home);
		check(on(world, server -> player(server, me).gameMode.getGameModeForPlayer()) == homeMode, "The winner's game mode was not restored");
		check(on(world, server -> player(server, first).level().dimension() == Level.OVERWORLD), "A beaten player was not sent home");
		check(on(world, server -> match().isDone()), "The match would start again");
		BuildTransmuter.LOGGER.info("RESULT match with three players finished");

		on(world, server -> {
			server.getPlayerList().remove(player(server, first));
			server.getPlayerList().remove(player(server, second));
			return true;
		});
	}

	private static void soloMatch(ClientGameTestContext context, TestSingleplayerContext world) {
		BuildTransmuter.config().arenaShrinkSeconds = 5;
		world.getServer().runCommand("deathmatch start");
		waitFor(context, world, "the solo match to start", 500, server -> match().phase() == Phase.FIGHT);
		waitFor(context, world, "the solo match to end", 400, server -> match().phase() == Phase.WAITING);
		world.getServer().runCommand("deathmatch timer 30");
		check(on(world, server -> !match().isDone() && match().secondsLeft() > 1790), "The timer command did not work");
		context.waitTicks(20);
		context.takeScreenshot("deathmatch_back_home");
		BuildTransmuter.LOGGER.info("RESULT solo match finished");
	}

	// ---- Helpers --------------------------------------------------------------------------------

	private interface ServerQuery<T> {
		T run(MinecraftServer server);
	}

	private static <T> T on(TestSingleplayerContext world, ServerQuery<T> query) {
		return world.getServer().computeOnServer(query::run);
	}

	private static void waitFor(ClientGameTestContext context, TestSingleplayerContext world, String what, int ticks, Predicate<MinecraftServer> done) {
		for (int i = 0; i < ticks; i++) {
			if (on(world, done::test)) {
				return;
			}

			context.waitTick();
		}

		throw new AssertionError("Gave up waiting for " + what);
	}

	private static Deathmatch match() {
		return Deathmatch.get();
	}

	private static ServerPlayer player(MinecraftServer server, UUID id) {
		return server.getPlayerList().getPlayer(id);
	}

	/** A second player without a second game: joins like anyone else, but its packets go nowhere. */
	private static UUID addBot(MinecraftServer server, String name) {
		GameProfile profile = new GameProfile(UUID.randomUUID(), name);
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
		ServerPlayer bot = new ServerPlayer(server, server.overworld(), profile, cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, bot, cookie);
		bot.setGameMode(GameType.SURVIVAL);
		return profile.id();
	}

	/** A real game reports back after changing dimension. Until then the player cannot be hurt. */
	private static void ready(ServerPlayer bot) {
		bot.hasChangedDimension();
		bot.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
	}

	private static boolean hurt(ServerPlayer bot, float amount) {
		return bot.hurtServer(bot.level(), bot.damageSources().outOfBorder(), amount);
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
