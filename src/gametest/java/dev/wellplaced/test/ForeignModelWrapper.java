package dev.wellplaced.test;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.resources.Identifier;

/** Wraps all block models after this mod, like mods for connected textures do. Without it the tests would miss endless recursion. */
public final class ForeignModelWrapper implements ClientModInitializer {
	private static final Identifier PARTS_PHASE = Identifier.fromNamespaceAndPath("wellplaced", "parts");
	private static final Identifier LAST_PHASE = Identifier.fromNamespaceAndPath("wellplaced-test", "last");

	@Override
	public void onInitializeClient() {
		ModelLoadingPlugin.register(context -> {
			context.modifyBlockModelAfterBake().addPhaseOrdering(PARTS_PHASE, LAST_PHASE);
			context.modifyBlockModelAfterBake().register(LAST_PHASE, (model, modelContext) -> new ForeignModel(model));
		});
	}

	/** A model of another mod that only passes everything on. */
	private static final class ForeignModel extends WrapperBlockStateModel {
		/** Wraps the model. */
		ForeignModel(BlockStateModel wrapped) {
			super(wrapped);
		}
	}
}
