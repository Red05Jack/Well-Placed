package dev.wellplaced.mixin;

import dev.wellplaced.slab.VerticalSlabs;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.Mixin;

/** Lets upright slabs burn like the original ones. */
@Mixin(FireBlock.class)
abstract class FireBlockMixin {
	@ModifyVariable(
		method = {
			"getBurnOdds(Lnet/minecraft/world/level/block/state/BlockState;)I",
			"getIgniteOdds(Lnet/minecraft/world/level/block/state/BlockState;)I"
		},
		at = @At("HEAD"),
		argsOnly = true
	)
	private BlockState wellplaced$useSlab(BlockState state) {
		return VerticalSlabs.Lying(state);
	}
}
