package dev.buildtransmuter.deathmatch;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import dev.buildtransmuter.BuildTransmuter;
import dev.buildtransmuter.config.ModConfig;

/**
 * Counts play time, then moves everyone into the arena for a last-player-standing fight inside a closing border.
 *
 * <p>Nobody really dies in the arena: a beaten player keeps their items (unless the config says otherwise), watches the rest as a spectator, and goes
 * back to where they were when the match ends.
 */
public final class Deathmatch {
	public enum Phase {
		/** The timer is running, or the match has already been played. */
		WAITING,
		/** Everyone is in the arena, but nobody can be hurt and the border stands still. */
		GRACE,
		FIGHT,
		VICTORY
	}

	private static final int SECOND = 20;
	private static final int BAR_SECONDS = 300;
	private static final int BUILD_SECONDS = 30;
	private static final int RESTART_SECONDS = 60;
	private static final int COMMAND_SECONDS = 10;
	private static final int VICTORY_SECONDS = 10;
	private static final int OFFLINE_SECONDS = 30;
	private static final Set<Integer> CHAT_WARNINGS = Set.of(900, 600, 300, 120, 60, 30);

	private static @Nullable Deathmatch current;

	private final MinecraftServer server;
	private final DeathmatchData data;
	private final Announcer announcer;
	private final ServerLevel arenaLevel;
	private final ServerBossEvent bar = new ServerBossEvent(UUID.randomUUID(), Component.empty(),
			BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);

	private final Set<UUID> fighters = new LinkedHashSet<>();
	private final Map<UUID, Integer> offlineTicks = new HashMap<>();
	private @Nullable Arena arena;
	private Phase phase = Phase.WAITING;
	private int phaseTicks;
	private int startingFighters;
	/** Started by command, which also works when the timer is off or there are too few players. */
	private boolean forced;

	private Deathmatch(MinecraftServer server, ServerLevel arenaLevel) {
		this.server = server;
		this.arenaLevel = arenaLevel;
		this.data = server.overworld().getDataStorage().computeIfAbsent(DeathmatchData.TYPE);
		this.announcer = new Announcer(server);

		// The world was closed during a match: put the rules back and give everyone a minute's notice.
		this.restorePvp();
		int latest = limitTicks() - RESTART_SECONDS * SECOND;

		if (!this.data.isDone() && this.data.playedTicks() > latest) {
			this.data.setPlayedTicks(Math.max(0, latest));
		}
	}

	public static void initialize() {
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			ServerLevel level = server.getLevel(Arena.DIMENSION);

			if (level == null) {
				BuildTransmuter.LOGGER.error("The arena dimension is missing, so there will be no deathmatch");
			} else {
				current = new Deathmatch(server, level);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> current = null);

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (current != null) {
				current.tick();
			}
		});

		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
				current == null || !(entity instanceof ServerPlayer player) || !current.isSafe(player));
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) ->
				current == null || !(entity instanceof ServerPlayer player) || !current.catchDeath(player, source));
	}

	/** Null when no world is running or the arena dimension is missing. */
	public static @Nullable Deathmatch get() {
		return current;
	}

	// ---- State, for the command and tests -------------------------------------------------------

	public Phase phase() {
		return this.phase;
	}

	public boolean isDone() {
		return this.data.isDone();
	}

	public boolean isFighting(ServerPlayer player) {
		return this.fighters.contains(player.getUUID());
	}

	public int fightersLeft() {
		return this.fighters.size();
	}

	public @Nullable Arena arena() {
		return this.arena;
	}

	public int secondsLeft() {
		return (Math.max(0, limitTicks() - this.data.playedTicks()) + SECOND - 1) / SECOND;
	}

	/** Restarts the timer so that this much time is left, even if the match has already been played. */
	public void setSecondsLeft(int seconds) {
		this.data.setDone(false);
		this.data.setPlayedTicks(limitTicks() - seconds * SECOND);
	}

	private static int limitTicks() {
		return BuildTransmuter.config().deathmatchMinutes * 60 * SECOND;
	}

	// ---- Ticking --------------------------------------------------------------------------------

	private void tick() {
		// The timer and the match both wait while nobody is online.
		if (this.server.getPlayerList().getPlayers().isEmpty()) {
			return;
		}

		switch (this.phase) {
			case WAITING -> this.tickTimer();
			case GRACE -> this.tickGrace();
			case FIGHT -> this.tickFight();
			case VICTORY -> this.tickVictory();
		}
	}

	private void tickTimer() {
		// Also catches players who were offline when the match ended.
		this.sendEveryoneHome();

		if (!this.forced && (!BuildTransmuter.config().deathmatchEnabled || this.data.isDone())) {
			this.bar.removeAllPlayers();
			return;
		}

		int left = limitTicks() - this.data.playedTicks();

		if (left > 0) {
			this.data.setPlayedTicks(this.data.playedTicks() + 1);
		}

		if (left <= BUILD_SECONDS * SECOND) {
			this.prepareArena().buildSome();
		}

		if (left > 0 && left % SECOND == 0) {
			this.countDown(left / SECOND);
		}

		if (left <= 0) {
			if (this.forced || this.server.getPlayerList().getPlayers().size() >= BuildTransmuter.config().deathmatchMinPlayers) {
				this.start();
			} else {
				this.showBar(Component.translatable("deathmatch.buildtransmuter.need_players", BuildTransmuter.config().deathmatchMinPlayers), 1.0F);
			}
		}
	}

	private void countDown(int seconds) {
		if (CHAT_WARNINGS.contains(seconds)) {
			this.announcer.chat(text("warning", clock(seconds)).withStyle(ChatFormatting.GOLD));
			this.announcer.sound(SoundEvents.PLAYER_LEVELUP, 0.6F, 0.6F);
		}

		if (seconds <= 10) {
			this.announcer.title(Component.literal(Integer.toString(seconds)).withStyle(ChatFormatting.RED), text("soon"), 16);
			this.announcer.sound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.0F, 0.7F);
		}

		if (seconds <= BAR_SECONDS) {
			this.showBar(text("bar_timer", clock(seconds)), seconds / (float) BAR_SECONDS);
		} else {
			this.bar.removeAllPlayers();
		}
	}

	// ---- Start ----------------------------------------------------------------------------------

	/** Starts after a short countdown, which leaves time to build the arena. Returns false if a match is already running. */
	public boolean startSoon() {
		if (this.phase != Phase.WAITING) {
			return false;
		}

		if (this.data.isDone() || this.secondsLeft() > COMMAND_SECONDS) {
			this.setSecondsLeft(COMMAND_SECONDS);
		}

		this.forced = true;
		return true;
	}

	/** Starts at once, whatever the timer says. Returns false if a match is already running. */
	public boolean start() {
		if (this.phase != Phase.WAITING) {
			return false;
		}

		ModConfig config = BuildTransmuter.config();
		Arena newArena = this.prepareArena();

		while (!newArena.isBuilt()) {
			newArena.buildSome();
		}

		newArena.openBorder();

		if (!this.arenaLevel.getGameRules().get(GameRules.PVP)) {
			this.arenaLevel.getGameRules().set(GameRules.PVP, true, this.server);
			this.data.setRestorePvpOff(true);
		}

		List<ServerPlayer> players = new ArrayList<>(this.server.getPlayerList().getPlayers().stream().filter(ServerPlayer::isAlive).toList());
		Collections.shuffle(players);
		this.forced = false;
		this.fighters.clear();
		this.offlineTicks.clear();
		this.setPhase(Phase.GRACE);

		for (int i = 0; i < players.size(); i++) {
			this.addFighter(players.get(i), newArena.spawn(i, players.size()));
		}

		this.announcer.title(text("title").withStyle(ChatFormatting.RED), text("last_one"), 50);
		this.announcer.sound(SoundEvents.ENDER_DRAGON_GROWL, 0.7F, 1.0F);
		this.announcer.chat(text(config.losersDropItems ? "rules_drop" : "rules", config.arenaGraceSeconds).withStyle(ChatFormatting.GOLD));
		return true;
	}

	private Arena prepareArena() {
		if (this.arena == null) {
			this.arena = new Arena(this.arenaLevel, BuildTransmuter.config().arenaSize);
		}

		return this.arena;
	}

	private void addFighter(ServerPlayer player, Vec3 spot) {
		this.data.rememberReturn(player.getUUID(), ReturnPoint.of(player));
		this.fighters.add(player.getUUID());
		this.startingFighters = this.fighters.size();
		teleport(player, this.arenaLevel, spot, Arena.facingCenter(spot), 0.0F);
		// Adventure mode: weapons and food work, but nobody can dig in or wall themselves off.
		player.setGameMode(GameType.ADVENTURE);
		refresh(player);
	}

	// ---- Match ----------------------------------------------------------------------------------

	private void tickGrace() {
		int total = BuildTransmuter.config().arenaGraceSeconds * SECOND;
		int left = total - this.phaseTicks++;

		// Players who were on the death screen when it started can still join in.
		for (ServerPlayer player : this.server.getPlayerList().getPlayers()) {
			if (player.isAlive() && !this.isFighting(player)) {
				this.addFighter(player, this.arena.spawn(this.fighters.size() * 5 + 2, 16));
			}
		}

		this.checkFighters();

		if (left > 0) {
			if (left % SECOND == 0) {
				this.showBar(text("bar_grace", left / SECOND), left / (float) total);
				this.announcer.sound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.7F, 1.0F);
			}

			return;
		}

		ModConfig config = BuildTransmuter.config();
		this.setPhase(Phase.FIGHT);
		this.arena.closeBorder(config.arenaFinalSize, config.arenaShrinkSeconds * SECOND);
		this.announcer.title(text("fight").withStyle(ChatFormatting.RED), text("border_moving"), 40);
		this.announcer.sound(SoundEvents.BEACON_DEACTIVATE, 1.0F, 0.6F);
	}

	private void tickFight() {
		ModConfig config = BuildTransmuter.config();
		int shrinkTicks = config.arenaShrinkSeconds * SECOND;
		int suddenDeathAt = shrinkTicks + config.suddenDeathSeconds * SECOND;
		this.phaseTicks++;

		this.watchOthers();
		this.checkFighters();

		if (this.phaseTicks % 10 == 0) {
			for (ServerPlayer player : this.onlineFighters()) {
				if (!this.arena.isInsideBorder(player.position())) {
					player.hurtServer(this.arenaLevel, player.damageSources().outOfBorder(), (float) config.arenaBorderDamage);
				}
			}
		}

		// Two players hiding from each other must not keep the match going forever.
		if (this.startingFighters > 1 && this.phaseTicks >= suddenDeathAt) {
			if (this.phaseTicks == suddenDeathAt) {
				this.announcer.title(text("sudden_death").withStyle(ChatFormatting.DARK_RED), text("sudden_death_info"), 40);
			}

			if (this.phaseTicks % SECOND == 0) {
				for (ServerPlayer player : this.onlineFighters()) {
					if (this.fighters.size() > 1) {
						player.hurtServer(this.arenaLevel, player.damageSources().outOfBorder(), 1.0F);
					}
				}
			}
		}

		if (this.phaseTicks % SECOND == 0) {
			int left = Math.max(0, shrinkTicks - this.phaseTicks) / SECOND;
			this.showBar(text("bar_fight", this.fighters.size(), clock(left)), left * SECOND / (float) shrinkTicks);
		}

		boolean solo = this.startingFighters == 1;

		if (this.fighters.isEmpty() || (solo ? this.phaseTicks >= shrinkTicks : this.fighters.size() == 1)) {
			this.finish();
		}
	}

	private List<ServerPlayer> onlineFighters() {
		return this.server.getPlayerList().getPlayers().stream().filter(this::isFighting).toList();
	}

	/** Brings back fighters who left the arena, and drops those who really died or stayed offline too long. */
	private void checkFighters() {
		for (UUID id : List.copyOf(this.fighters)) {
			ServerPlayer player = this.server.getPlayerList().getPlayer(id);

			if (player == null) {
				if (this.offlineTicks.merge(id, 1, Integer::sum) > OFFLINE_SECONDS * SECOND) {
					this.fighters.remove(id);
					this.announcer.chat(text("left", this.fighters.size()).withStyle(ChatFormatting.GRAY));
				}

				continue;
			}

			this.offlineTicks.remove(id);

			if (!player.isAlive()) {
				this.fighters.remove(id);
			} else if (player.level() != this.arenaLevel) {
				teleport(player, this.arenaLevel, this.arena.center(), player.getYRot(), 0.0F);
			}
		}
	}

	/** Everyone who is not fighting watches from above, including players who join late. */
	private void watchOthers() {
		if (this.phaseTicks % 10 != 0) {
			return;
		}

		for (ServerPlayer player : this.server.getPlayerList().getPlayers()) {
			if (!player.isAlive() || this.isFighting(player)) {
				continue;
			}

			this.data.rememberReturn(player.getUUID(), ReturnPoint.of(player));

			if (!player.isSpectator()) {
				player.setGameMode(GameType.SPECTATOR);
			}

			if (player.level() != this.arenaLevel) {
				teleport(player, this.arenaLevel, this.arena.overview(), player.getYRot(), 60.0F);
			}
		}
	}

	private boolean isSafe(ServerPlayer player) {
		return (this.phase == Phase.GRACE || this.phase == Phase.VICTORY) && player.level() == this.arenaLevel;
	}

	/** Turns a death in the arena into an elimination. Returns true when the player should not die. */
	private boolean catchDeath(ServerPlayer player, DamageSource source) {
		if (this.phase != Phase.FIGHT || !this.isFighting(player)) {
			return false;
		}

		boolean hasTotem = player.getMainHandItem().getItem() == Items.TOTEM_OF_UNDYING || player.getOffhandItem().getItem() == Items.TOTEM_OF_UNDYING;

		if (hasTotem && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return false; // Minecraft uses the totem next.
		}

		this.fighters.remove(player.getUUID());
		this.announcer.chat(source.getLocalizedDeathMessage(player));
		this.announcer.chat(text("eliminated", player.getDisplayName(), this.fighters.size()).withStyle(ChatFormatting.RED));
		this.announcer.sound(SoundEvents.LIGHTNING_BOLT_THUNDER, 0.6F, 1.0F);

		if (BuildTransmuter.config().losersDropItems) {
			player.getInventory().dropAll();
		}

		refresh(player);
		player.setGameMode(GameType.SPECTATOR);
		return true;
	}

	// ---- End ------------------------------------------------------------------------------------

	private void finish() {
		this.setPhase(Phase.VICTORY);
		ServerPlayer winner = this.winner();
		Component title = winner == null ? text("draw") : text("winner", winner.getDisplayName()).withStyle(ChatFormatting.GOLD);

		this.announcer.title(title, text("going_home", VICTORY_SECONDS), 80);
		this.announcer.chat(title);
		this.announcer.sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F, 1.0F);
		this.showBar(title, 1.0F);
	}

	private @Nullable ServerPlayer winner() {
		return this.fighters.size() == 1 ? this.server.getPlayerList().getPlayer(this.fighters.iterator().next()) : null;
	}

	private void tickVictory() {
		if (this.phaseTicks++ % 15 == 0) {
			ServerPlayer winner = this.winner();
			Vec3 center = winner == null || winner.level() != this.arenaLevel ? this.arena.center() : winner.position();
			Announcer.firework(this.arenaLevel, center.add(this.arenaLevel.getRandom().nextDouble() * 6 - 3, 2, this.arenaLevel.getRandom().nextDouble() * 6 - 3));
		}

		if (this.phaseTicks >= VICTORY_SECONDS * SECOND) {
			this.close();
		}
	}

	/** Ends a running match without a winner. Returns false if there is none. */
	public boolean stop() {
		if (this.phase == Phase.WAITING) {
			return false;
		}

		this.close();
		return true;
	}

	private void close() {
		this.setPhase(Phase.WAITING);
		this.fighters.clear();
		this.arena = null; // Built again, with the current settings, before the next match.
		this.bar.removeAllPlayers();
		this.restorePvp();
		this.data.setPlayedTicks(0);
		this.data.setDone(!BuildTransmuter.config().deathmatchRepeats);
		this.sendEveryoneHome();
	}

	private void restorePvp() {
		if (this.data.shouldRestorePvpOff()) {
			this.arenaLevel.getGameRules().set(GameRules.PVP, false, this.server);
			this.data.setRestorePvpOff(false);
		}
	}

	private void sendEveryoneHome() {
		for (ServerPlayer player : this.server.getPlayerList().getPlayers()) {
			if (!player.isAlive() || !this.data.hasReturn(player.getUUID())) {
				continue;
			}

			ReturnPoint home = this.data.takeReturn(player.getUUID());
			ServerLevel level = this.server.getLevel(home.pos().dimension());

			if (level != null) {
				teleport(player, level, Vec3.atBottomCenterOf(home.pos().pos()), home.yaw(), home.pitch());
			} else {
				teleport(player, this.server.overworld(), Vec3.atBottomCenterOf(this.server.overworld().getRespawnData().pos()), 0.0F, 0.0F);
			}

			player.setGameMode(home.gameType());
			refresh(player);
		}
	}

	// ---- Helpers --------------------------------------------------------------------------------

	private void setPhase(Phase phase) {
		this.phase = phase;
		this.phaseTicks = 0;
	}

	private void showBar(Component name, float progress) {
		this.bar.setName(name);
		this.bar.setProgress(Math.clamp(progress, 0.0F, 1.0F));
		this.server.getPlayerList().getPlayers().forEach(this.bar::addPlayer);
	}

	private static void refresh(ServerPlayer player) {
		player.setHealth(player.getMaxHealth());
		player.clearFire();
		player.getFoodData().setFoodLevel(20);
		player.getFoodData().setSaturation(5.0F);
	}

	private static void teleport(ServerPlayer player, ServerLevel level, Vec3 to, float yaw, float pitch) {
		player.stopRiding();
		player.teleportTo(level, to.x, to.y, to.z, Set.of(), yaw, pitch, true);
		player.resetFallDistance();
	}

	private static MutableComponent text(String key, Object... args) {
		return Component.translatable("deathmatch.buildtransmuter." + key, args);
	}

	public static String clock(int seconds) {
		return String.format("%d:%02d", seconds / 60, seconds % 60);
	}
}
