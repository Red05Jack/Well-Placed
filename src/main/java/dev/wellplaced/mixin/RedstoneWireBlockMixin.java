package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.wellplaced.part.WireSteps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

/** Lets redstone dust lie on stairs and upright slabs and connect over half steps. */
@Mixin(RedstoneWireBlock.class)
abstract class RedstoneWireBlockMixin {
	@ModifyReturnValue(method = "canSurviveOn", at = @At("RETURN"))
	private boolean wellplaced$lieOnHalves(boolean original, BlockGetter level, BlockPos pos, BlockState state) {
		return original || WireSteps.CarriesDust(state);
	}

	@ModifyReturnValue(
		method = "getConnectingSide(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Z)Lnet/minecraft/world/level/block/state/properties/RedstoneSide;",
		at = @At("RETURN")
	)
	private RedstoneSide wellplaced$climbHalfSteps(RedstoneSide original, BlockGetter getter, BlockPos pos, Direction direction, boolean canConnectUp) {
		return canConnectUp && getter instanceof Level level && WireSteps.LeadsUp(level, pos, direction) ? RedstoneSide.UP : original;
	}
}
