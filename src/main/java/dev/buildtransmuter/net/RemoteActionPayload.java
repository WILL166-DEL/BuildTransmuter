package dev.buildtransmuter.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import dev.buildtransmuter.BuildTransmuter;
import dev.buildtransmuter.item.RemoteActions;

/**
 * Client to server: "my remote does this". Covers mode selection, region edits, the consume switch and the
 * scan trigger. It carries no positions: corners use the player's own server-side position.
 */
public record RemoteActionPayload(int action, int value) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<RemoteActionPayload> TYPE = new CustomPacketPayload.Type<>(BuildTransmuter.id("remote_action"));
	public static final StreamCodec<RegistryFriendlyByteBuf, RemoteActionPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, RemoteActionPayload::action,
			ByteBufCodecs.VAR_INT, RemoteActionPayload::value,
			RemoteActionPayload::new
	);

	public static RemoteActionPayload of(RemoteActions.Action action, int value) {
		return new RemoteActionPayload(action.ordinal(), value);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
