package dev.buildtransmuter.deathmatch;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jspecify.annotations.Nullable;

import net.minecraft.core.UUIDUtil;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import dev.buildtransmuter.BuildTransmuter;

/** What must survive a restart: the timer, whether the match has happened, and everyone's way home. */
public final class DeathmatchData extends SavedData {
	private static final Codec<DeathmatchData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.INT.optionalFieldOf("played_ticks", 0).forGetter(data -> data.playedTicks),
			Codec.BOOL.optionalFieldOf("done", false).forGetter(data -> data.done),
			Codec.BOOL.optionalFieldOf("restore_pvp_off", false).forGetter(data -> data.restorePvpOff),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, ReturnPoint.CODEC).optionalFieldOf("returns", Map.of()).forGetter(data -> data.returns)
	).apply(instance, DeathmatchData::new));

	public static final SavedDataType<DeathmatchData> TYPE = new SavedDataType<>(
			BuildTransmuter.id("deathmatch"), DeathmatchData::new, CODEC, null);

	private int playedTicks;
	private boolean done;
	private boolean restorePvpOff;
	private final Map<UUID, ReturnPoint> returns = new HashMap<>();

	public DeathmatchData() {
	}

	private DeathmatchData(int playedTicks, boolean done, boolean restorePvpOff, Map<UUID, ReturnPoint> returns) {
		this.playedTicks = playedTicks;
		this.done = done;
		this.restorePvpOff = restorePvpOff;
		this.returns.putAll(returns);
	}

	public int playedTicks() {
		return this.playedTicks;
	}

	public void setPlayedTicks(int ticks) {
		this.playedTicks = ticks;
		this.setDirty();
	}

	public boolean isDone() {
		return this.done;
	}

	public void setDone(boolean done) {
		this.done = done;
		this.setDirty();
	}

	public boolean shouldRestorePvpOff() {
		return this.restorePvpOff;
	}

	public void setRestorePvpOff(boolean restore) {
		this.restorePvpOff = restore;
		this.setDirty();
	}

	public boolean hasReturn(UUID player) {
		return this.returns.containsKey(player);
	}

	/** Keeps the first one, so a player who is already in the arena cannot overwrite their way home. */
	public void rememberReturn(UUID player, ReturnPoint point) {
		this.returns.putIfAbsent(player, point);
		this.setDirty();
	}

	public @Nullable ReturnPoint takeReturn(UUID player) {
		this.setDirty();
		return this.returns.remove(player);
	}
}
