package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.wellplaced.part.PartStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Lets the crosshair hit parts. */
@Mixin(ClipContext.class)
abstract class ClipContextMixin {
	@Shadow
	@Final
	private ClipContext.Block block;

	@ModifyReturnValue(method = "getBlockShape", at = @At("RETURN"))
	private VoxelShape wellplaced$addPartOutlines(VoxelShape original, BlockState state, BlockGetter getter, BlockPos pos) {
		if (this.block == ClipContext.Block.OUTLINE && getter instanceof Level level) {
			VoxelShape parts = PartStorage.Cell(level, pos).Outline();
			return parts.isEmpty() ? original : Shapes.or(original, parts);
		}

		return original;
	}
}
