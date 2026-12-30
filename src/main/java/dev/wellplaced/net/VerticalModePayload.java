package dev.wellplaced.net;

import dev.wellplaced.slab.VerticalMode;
import dev.wellplaced.WellPlaced;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.RegistryFriendlyByteBuf;

/** Tells the server that a player wants to place slabs upright or lying. */
public record VerticalModePayload(boolean isActive) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<VerticalModePayload> TYPE = new CustomPacketPayload.Type<>(WellPlaced.Id("vertical_mode"));
	private static final StreamCodec<RegistryFriendlyByteBuf, VerticalModePayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.BOOL, VerticalModePayload::isActive,
		VerticalModePayload::new
	);

	/** Registers the packet and what the server does with it. */
	public static void Register() {
		PayloadTypeRegistry.serverboundPlay().register(TYPE, STREAM_CODEC);
		ServerPlayNetworking.registerGlobalReceiver(TYPE, (payload, context) -> VerticalMode.Set(context.player(), payload.isActive()));
	}

	@Override
	public CustomPacketPayload.Type<VerticalModePayload> type() {
		return TYPE;
	}
}
