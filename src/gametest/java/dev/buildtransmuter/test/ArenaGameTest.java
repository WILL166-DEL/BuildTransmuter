package dev.buildtransmuter.test;

import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import dev.buildtransmuter.BuildTransmuter;
import dev.buildtransmuter.deathmatch.Arena;
import dev.buildtransmuter.deathmatch.ArenaDesign;
import dev.buildtransmuter.deathmatch.ArenaTile;

/** Builds the arena, checks that players can stand where they should, and saves pictures of it. */
@SuppressWarnings("UnstableApiUsage")
public class ArenaGameTest implements FabricClientGameTest {
	private record View(String name, double x, double y, double z, double lookX, double lookY, double lookZ) {
	}

	private static final View[] VIEWS = {
			new View("arena_overview", 44, 46, 56, 0, 8, 0),
			new View("arena_from_the_stage", 0.5, 6, 9, 0.5, 13, -30),
			new View("arena_weapons", -7, 7, -6, 0, 14, -31),
			new View("arena_food", 9, 7, -2, 29, 8, -9.5),
			new View("arena_armoury", 3, 7, 8, 18, 7, 25),
			new View("arena_utility", -4, 7, 7, -18, 11, 25),
			new View("arena_ore", -9, 7, 2, -29, 10, -9.5),
			new View("arena_from_above", 0.5, 62, 1, 0.5, 0, 0)
	};

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getClientLevel().waitForChunksRender();
			long started = System.nanoTime();
			Arena arena = world.getServer().computeOnServer(server -> {
				Arena built = new Arena(server.getLevel(Arena.DIMENSION), 100);

				while (!built.isBuilt()) {
					built.buildSome();
				}

				return built;
			});
			BuildTransmuter.LOGGER.info("RESULT arena built in {} ms", (System.nanoTime() - started) / 1_000_000);

			world.getServer().runOnServer(server -> checkArena(arena));
			int renderDistance = context.computeOnClient(client -> {
				int before = client.options.renderDistance().get();
				client.options.renderDistance().set(6);
				client.options.hideGui = true;
				return before;
			});

			for (View view : VIEWS) {
				world.getServer().runOnServer(server -> look(player(server), arena, view));
				// Waiting for every chunk takes too long without a graphics card, so give it a fixed time.
				context.waitTicks(80);
				context.takeScreenshot(view.name());
			}

			context.runOnClient(client -> {
				client.options.hideGui = false;
				client.options.renderDistance().set(renderDistance);
			});
		}
	}

	private static void checkArena(Arena arena) {
		int wrong = 0;

		for (int x = -ArenaDesign.RADIUS; x <= ArenaDesign.RADIUS; x++) {
			for (int z = -ArenaDesign.RADIUS; z <= ArenaDesign.RADIUS; z++) {
				for (int y = ArenaDesign.BOTTOM; y <= ArenaDesign.TOP; y++) {
					if (arena.level().getBlockState(arena.toWorld(x, y, z)).getBlock() != Arena.block(ArenaDesign.get().tileAt(x, y, z))) {
						wrong++;
					}
				}
			}
		}

		check(wrong == 0, wrong + " blocks differ from the plan");

		for (int count = 1; count <= 32; count++) {
			for (int i = 0; i < count; i++) {
				checkStanding(arena, arena.spawn(i, count));
			}
		}

		// The whole area inside the final border must be level and open.
		for (int x = -5; x <= 5; x++) {
			for (int z = -5; z <= 5; z++) {
				checkStanding(arena, arena.center().add(x, 0, z));
			}
		}

		check(ArenaDesign.get().tileAt(0, 12, 0) == ArenaTile.AIR, "Spectators would start inside a block");
	}

	private static void checkStanding(Arena arena, Vec3 spot) {
		BlockPos feet = BlockPos.containing(spot);
		check(arena.level().getBlockState(feet).isAir() && arena.level().getBlockState(feet.above(1)).isAir(), "Something is in the way at " + feet);
		check(!arena.level().getBlockState(feet.below(1)).isAir(), "There is no floor at " + feet);
	}

	private static void look(ServerPlayer player, Arena arena, View view) {
		BlockPos floor = arena.toWorld(0, 0, 0);
		double dx = view.lookX() - view.x();
		double dy = view.lookY() - view.y();
		double dz = view.lookZ() - view.z();
		float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));

		player.setGameMode(GameType.SPECTATOR);
		player.teleportTo(arena.level(), view.x(), floor.getY() + view.y() - player.getEyeHeight(), view.z(), Set.of(), yaw, pitch, true);
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().get(0);
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
