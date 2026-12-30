package dev.wellplaced.net;

import dev.wellplaced.rules.NormalMode;
import dev.wellplaced.WellPlaced;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.RegistryFriendlyByteBuf;

/** Tells the server that a player wants to place blocks as without the mod. */
public record NormalModePayload(boolean isActive) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<NormalModePayload> TYPE = new CustomPacketPayload.Type<>(WellPlaced.Id("normal_mode"));
	private static final StreamCodec<RegistryFriendlyByteBuf, NormalModePayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.BOOL, NormalModePayload::isActive,
		NormalModePayload::new
	);

	/** Registers the packet and what the server does with it. */
	public static void Register() {
		PayloadTypeRegistry.serverboundPlay().register(TYPE, STREAM_CODEC);
		ServerPlayNetworking.registerGlobalReceiver(TYPE, (payload, context) -> NormalMode.Set(context.player(), payload.isActive()));
	}

	@Override
	public CustomPacketPayload.Type<NormalModePayload> type() {
		return TYPE;
	}
}
