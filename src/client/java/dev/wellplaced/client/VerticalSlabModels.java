package dev.wellplaced.client;

import dev.wellplaced.slab.VerticalSlabBlock;
import dev.wellplaced.slab.VerticalSlabs;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/** Provides the models of all upright slabs without any files. */
final class VerticalSlabModels {
	private VerticalSlabModels() {
	}

	/** Gives every state of every upright slab a model. */
	static void Register(ModelLoadingPlugin.Context context) {
		for (VerticalSlabBlock block : VerticalSlabs.All()) {
			context.registerBlockStateResolver(block, resolver ->
				block.getStateDefinition().getPossibleStates().forEach(state -> resolver.setModel(state, new Root(block)))
			);
		}
	}

	/** Creates the model of a state. It needs no other models, because it looks them up when it is drawn. */
	private record Root(VerticalSlabBlock block) implements BlockStateModel.UnbakedRoot {
		@Override
		public BlockStateModel bake(BlockState state, ModelBaker baker) {
			BlockState whole = this.block.SlabState(state).setValue(SlabBlock.TYPE, SlabType.DOUBLE).setValue(SlabBlock.WATERLOGGED, false);
			return new VerticalSlabModel(whole, state.getValue(VerticalSlabBlock.FACING));
		}

		@Override
		public Object visualEqualityGroup(BlockState state) {
			return state;
		}

		@Override
		public void resolveDependencies(ResolvableModel.Resolver resolver) {
		}
	}
}
