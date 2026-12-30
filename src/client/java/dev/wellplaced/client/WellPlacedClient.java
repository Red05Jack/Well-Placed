package dev.wellplaced.client;

import dev.wellplaced.net.CellUpdatePayload;
import dev.wellplaced.net.RulesPayload;
import dev.wellplaced.part.PartHolder;
import dev.wellplaced.rules.Rules;
import dev.wellplaced.rules.RuleSet;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.chunk.LevelChunk;

/** Client entry point. Adds the drawing of parts to the models of the main blocks. */
public final class WellPlacedClient implements ClientModInitializer {
	/** After other mods, so connected textures only change the original models and not the moved parts. */
	private static final Identifier PARTS_PHASE = Identifier.fromNamespaceAndPath("wellplaced", "parts");

	@Override
	public void onInitializeClient() {
		ModelLoadingPlugin.register(context -> {
			context.modifyBlockModelAfterBake().addPhaseOrdering(ModelModifier.WRAP_LAST_PHASE, PARTS_PHASE);
			context.modifyBlockModelAfterBake().register(PARTS_PHASE, (model, modelContext) -> new PartHostModel(model));
		});
		ModelLoadingPlugin.register(VerticalSlabModels::Register);
		VerticalKey.Register();
		SettingsKey.Register();
		ClientPlayNetworking.registerGlobalReceiver(CellUpdatePayload.TYPE, (payload, context) -> ShowCell(context.client(), payload));
		ClientPlayNetworking.registerGlobalReceiver(RulesPayload.TYPE, (payload, context) -> Rules.SetClientRules(payload.rules()));
		ClientPlayConnectionEvents.DISCONNECT.register((listener, minecraft) -> Rules.SetClientRules(RuleSet.NOTHING));
	}

	/** Chunks that are not loaded yet arrive later together with all of their parts. */
	private static void ShowCell(Minecraft minecraft, CellUpdatePayload payload) {
		int chunkX = SectionPos.blockToSectionCoord(payload.pos().getX());
		int chunkZ = SectionPos.blockToSectionCoord(payload.pos().getZ());
		LevelChunk chunk = minecraft.level == null ? null : minecraft.level.getChunkSource().getChunkNow(chunkX, chunkZ);
		if (chunk != null) {
			((PartHolder) chunk).wellplaced$showCell(payload.pos(), payload.cell());
		}
	}
}
