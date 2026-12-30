package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.wellplaced.part.WireSteps;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.redstone.ExperimentalRedstoneWireEvaluator;
import net.minecraft.world.level.redstone.RedstoneWireEvaluator;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

/** Leads signals down from slabs and stairs in the experimental calculation. */
@Mixin(ExperimentalRedstoneWireEvaluator.class)
abstract class ExperimentalRedstoneWireEvaluatorMixin extends RedstoneWireEvaluator {
	private ExperimentalRedstoneWireEvaluatorMixin(RedstoneWireBlock wireBlock) {
		super(wireBlock);
	}

	@WrapOperation(
		method = "calculateCurrentChanges",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/redstone/ExperimentalRedstoneWireEvaluator;getIncomingWireSignal(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)I"
		)
	)
	private int wellplaced$comeDownHalfSteps(
		ExperimentalRedstoneWireEvaluator evaluator, Level level, BlockPos pos, Operation<Integer> original
	) {
		return Math.max(original.call(evaluator, level, pos), WireSteps.SignalFromAbove(level, pos, this::getWireSignal));
	}
}
