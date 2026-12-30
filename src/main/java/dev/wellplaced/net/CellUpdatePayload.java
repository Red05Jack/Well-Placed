package dev.wellplaced.net;

import dev.wellplaced.WellPlaced;
import dev.wellplaced.part.PartCell;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Tells the client the new data of a single block space. */
public record CellUpdatePayload(BlockPos pos, PartCell cell) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<CellUpdatePayload> TYPE = new CustomPacketPayload.Type<>(WellPlaced.Id("cell_update"));
	public static final StreamCodec<RegistryFriendlyByteBuf, CellUpdatePayload> STREAM_CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, CellUpdatePayload::pos,
		PartCell.STREAM_CODEC, CellUpdatePayload::cell,
		CellUpdatePayload::new
	);

	/** Registers the packet. */
	public static void Register() {
		PayloadTypeRegistry.clientboundPlay().register(TYPE, STREAM_CODEC);
	}

	@Override
	public CustomPacketPayload.Type<CellUpdatePayload> type() {
		return TYPE;
	}
}
