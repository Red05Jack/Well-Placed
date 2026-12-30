package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.wellplaced.slab.VerticalSlabBlock;
import dev.wellplaced.slab.VerticalSlabs;
import java.util.Optional;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

/** Lightning also cleans upright copper slabs. */
@Mixin(LightningBolt.class)
abstract class LightningBoltMixin {
	@WrapOperation(
		method = "*",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/WeatheringCopper;getFirst(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/level/block/state/BlockState;"
		)
	)
	private static BlockState wellplaced$cleanUprightSlab(BlockState state, Operation<BlockState> original) {
		return state.getBlock() instanceof VerticalSlabBlock
			? VerticalSlabs.Upright(original.call(VerticalSlabs.Lying(state)), state)
			: original.call(state);
	}

	@WrapOperation(
		method = "*",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/WeatheringCopper;getPrevious(Lnet/minecraft/world/level/block/state/BlockState;)Ljava/util/Optional;"
		)
	)
	private static Optional<BlockState> wellplaced$scrapeUprightSlab(BlockState state, Operation<Optional<BlockState>> original) {
		return state.getBlock() instanceof VerticalSlabBlock
			? original.call(VerticalSlabs.Lying(state)).map(previous -> VerticalSlabs.Upright(previous, state))
			: original.call(state);
	}
}
