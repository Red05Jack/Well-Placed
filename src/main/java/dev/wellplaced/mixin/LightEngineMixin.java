package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.wellplaced.part.LightView;
import dev.wellplaced.part.PartHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.lighting.LightEngine;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Lets light into the open half next to moved blocks. */
@Mixin(LightEngine.class)
abstract class LightEngineMixin {
	@Shadow
	protected abstract @Nullable LightChunk getChunk(int x, int z);

	@ModifyReturnValue(method = "getState", at = @At("RETURN"))
	private BlockState wellplaced$seeHalves(BlockState original, BlockPos pos) {
		LightChunk chunk = this.getChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
		return chunk instanceof PartHolder holder ? LightView.StateAt(holder.wellplaced$parts(), pos, original) : original;
	}
}
