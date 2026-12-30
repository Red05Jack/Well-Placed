package dev.wellplaced.net;

import dev.wellplaced.WellPlaced;
import dev.wellplaced.rules.BlockFilter;
import dev.wellplaced.rules.Feature;
import dev.wellplaced.rules.RuleSet;
import java.util.EnumSet;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Tells the client which rules apply on the server. */
public record RulesPayload(RuleSet rules) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<RulesPayload> TYPE = new CustomPacketPayload.Type<>(WellPlaced.Id("rules"));
	private static final StreamCodec<RegistryFriendlyByteBuf, List<String>> ENTRIES_STREAM_CODEC =
		ByteBufCodecs.STRING_UTF8.<RegistryFriendlyByteBuf>cast().apply(ByteBufCodecs.list());
	public static final StreamCodec<RegistryFriendlyByteBuf, RulesPayload> STREAM_CODEC = StreamCodec.of(RulesPayload::Write, RulesPayload::Read);

	/** Registers the packet. */
	public static void Register() {
		PayloadTypeRegistry.clientboundPlay().register(TYPE, STREAM_CODEC);
	}

	/** Writes the enabled functions and the blocked blocks. */
	private static void Write(RegistryFriendlyByteBuf buffer, RulesPayload payload) {
		EnumSet<Feature> enabled = EnumSet.noneOf(Feature.class);
		enabled.addAll(payload.rules().enabled());
		buffer.writeEnumSet(enabled, Feature.class);
		ENTRIES_STREAM_CODEC.encode(buffer, payload.rules().blocked().entries());
	}

	/** Reads the enabled functions and the blocked blocks. */
	private static RulesPayload Read(RegistryFriendlyByteBuf buffer) {
		return new RulesPayload(new RuleSet(buffer.readEnumSet(Feature.class), new BlockFilter(ENTRIES_STREAM_CODEC.decode(buffer))));
	}

	@Override
	public CustomPacketPayload.Type<RulesPayload> type() {
		return TYPE;
	}
}
