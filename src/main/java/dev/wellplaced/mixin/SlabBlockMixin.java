package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.wellplaced.part.PartStorage;
import dev.wellplaced.part.Spaces;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

/** Keeps a slab from merging into a space that other blocks share. */
@Mixin(SlabBlock.class)
abstract class SlabBlockMixin {
	@ModifyReturnValue(method = "canBeReplaced", at = @At("RETURN"))
	private boolean wellplaced$keepParts(boolean original, BlockState state, BlockPlaceContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		return original && PartStorage.Cell(level, pos).Parts().isEmpty() && Spaces.Protruding(level, pos, false).isEmpty();
	}
}
