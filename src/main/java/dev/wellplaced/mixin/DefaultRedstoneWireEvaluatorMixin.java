package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.wellplaced.part.WireSteps;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.redstone.DefaultRedstoneWireEvaluator;
import net.minecraft.world.level.redstone.RedstoneWireEvaluator;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Leads signals down from slabs and stairs. Up is already possible in the normal game. This wraps the whole calculation, because
 * Lithium replaces it with its own.
 */
@Mixin(value = DefaultRedstoneWireEvaluator.class, priority = 1500)
abstract class DefaultRedstoneWireEvaluatorMixin extends RedstoneWireEvaluator {
	private DefaultRedstoneWireEvaluatorMixin(RedstoneWireBlock wireBlock) {
		super(wireBlock);
	}

	@WrapMethod(method = "calculateTargetStrength")
	private int wellplaced$comeDownHalfSteps(Level level, BlockPos pos, Operation<Integer> original) {
		return Math.max(original.call(level, pos), WireSteps.SignalFromAbove(level, pos, this::getWireSignal));
	}
}
