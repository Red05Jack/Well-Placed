package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.wellplaced.part.RailHeights;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

/** Lets a rail lead up to a slab if there is a rail on it. */
@Mixin(BaseRailBlock.class)
abstract class BaseRailBlockMixin {
	@WrapOperation(
		method = "shouldBeRemoved",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/BaseRailBlock;canSupportRigidBlock(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z")
	)
	private static boolean wellplaced$leadUpToSlab(BlockGetter getter, BlockPos support, Operation<Boolean> original, BlockPos rail) {
		boolean isAhead = !support.equals(rail.below());
		return original.call(getter, support) || isAhead && getter instanceof Level level && RailHeights.IsLowered(level, support.above());
	}
}
