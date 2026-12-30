package dev.wellplaced.net;

import dev.wellplaced.WellPlaced;
import dev.wellplaced.part.PartTargetHolder;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Tells the server which part the player is mining, because the vanilla packet only contains the block position. */
public record TargetPartPayload(BlockPos pos, int slot) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<TargetPartPayload> TYPE = new CustomPacketPayload.Type<>(WellPlaced.Id("target_part"));
	private static final StreamCodec<RegistryFriendlyByteBuf, TargetPartPayload> STREAM_CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, TargetPartPayload::pos,
		ByteBufCodecs.VAR_INT, TargetPartPayload::slot,
		TargetPartPayload::new
	);

	/** Registers the packet and what the server does with it. */
	public static void Register() {
		PayloadTypeRegistry.serverboundPlay().register(TYPE, STREAM_CODEC);
		ServerPlayNetworking.registerGlobalReceiver(
			TYPE, (payload, context) -> ((PartTargetHolder) context.player().gameMode).wellplaced$setTarget(payload.pos(), payload.slot())
		);
	}

	@Override
	public CustomPacketPayload.Type<TargetPartPayload> type() {
		return TYPE;
	}
}
