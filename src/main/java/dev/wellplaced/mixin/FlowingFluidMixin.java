package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.wellplaced.part.MainBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;

/** A flowing liquid destroys the block in its way before it moves on. */
@Mixin(FlowingFluid.class)
abstract class FlowingFluidMixin {
	@WrapMethod(method = "spreadTo")
	private void wellplaced$postponeSpreading(
		LevelAccessor accessor, BlockPos pos, BlockState state, Direction direction, FluidState target, Operation<Void> original
	) {
		if (accessor instanceof ServerLevel level) {
			MainBlockEvents.Postpone(level, () -> original.call(accessor, pos, state, direction, target));
		} else {
			original.call(accessor, pos, state, direction, target);
		}
	}
}
