package dev.buildtransmuter.net;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import dev.buildtransmuter.BuildTransmuter;
import dev.buildtransmuter.block.ScannerMachineBlockEntity;

/**
 * Server to client: what the linked machine is set to. Feeds the wireframe preview and the remote screen.
 *
 * @param progress   -1 when idle, otherwise 0 to 100
 * @param openScreen true when the player just used the remote in the air
 */
public record MachineStatePayload(
		GlobalPos machine,
		int mode,
		boolean consume,
		Optional<BlockPos> corner1,
		Optional<BlockPos> corner2,
		int progress,
		boolean openScreen
) implements CustomPacketPayload {
	private static final StreamCodec<RegistryFriendlyByteBuf, Optional<BlockPos>> CORNER = ByteBufCodecs.optional(BlockPos.STREAM_CODEC).cast();

	public static final CustomPacketPayload.Type<MachineStatePayload> TYPE = new CustomPacketPayload.Type<>(BuildTransmuter.id("machine_state"));
	public static final StreamCodec<RegistryFriendlyByteBuf, MachineStatePayload> CODEC = StreamCodec.ofMember(MachineStatePayload::write, MachineStatePayload::read);

	public static MachineStatePayload of(ScannerMachineBlockEntity machine, boolean openScreen) {
		return new MachineStatePayload(
				GlobalPos.of(machine.getLevel().dimension(), machine.getBlockPos()),
				machine.mode().ordinal(),
				machine.consumesBuild(),
				Optional.ofNullable(machine.corner1()),
				Optional.ofNullable(machine.corner2()),
				machine.progress(),
				openScreen
		);
	}

	private static MachineStatePayload read(RegistryFriendlyByteBuf buf) {
		return new MachineStatePayload(
				GlobalPos.STREAM_CODEC.decode(buf),
				buf.readVarInt(),
				buf.readBoolean(),
				CORNER.decode(buf),
				CORNER.decode(buf),
				buf.readVarInt(),
				buf.readBoolean()
		);
	}

	private void write(RegistryFriendlyByteBuf buf) {
		GlobalPos.STREAM_CODEC.encode(buf, this.machine);
		buf.writeVarInt(this.mode);
		buf.writeBoolean(this.consume);
		CORNER.encode(buf, this.corner1);
		CORNER.encode(buf, this.corner2);
		buf.writeVarInt(this.progress);
		buf.writeBoolean(this.openScreen);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
