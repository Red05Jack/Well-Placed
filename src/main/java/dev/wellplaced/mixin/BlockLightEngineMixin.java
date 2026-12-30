package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.wellplaced.part.PartHolder;
import dev.wellplaced.part.PartMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.lighting.BlockLightEngine;
import net.minecraft.world.level.lighting.BlockLightSectionStorage;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Mixin;

/** Adds the light of parts to the light of the main block. The brightest one counts. */
@SuppressWarnings({"rawtypes", "unchecked"})
@Mixin(BlockLightEngine.class)
abstract class BlockLightEngineMixin extends LightEngine {
	private BlockLightEngineMixin(LightChunkGetter chunkSource, BlockLightSectionStorage storage) {
		super(chunkSource, storage);
	}

	@WrapOperation(
		method = "getEmission",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getLightEmission()I")
	)
	private int wellplaced$addPartLight(BlockState state, Operation<Integer> original, long node) {
		LightChunk chunk = this.getChunk(
			SectionPos.blockToSectionCoord(BlockPos.getX(node)), SectionPos.blockToSectionCoord(BlockPos.getZ(node))
		);
		PartMap parts = chunk instanceof PartHolder holder ? holder.wellplaced$parts() : PartMap.EMPTY;
		if (parts.IsEmpty()) {
			return original.call(state);
		}

		// The given state may only stand for the shape, see LightView.
		return Math.max(original.call(chunk.getBlockState(BlockPos.of(node))), parts.Get(node).LightEmission());
	}

	@Inject(method = "propagateLightSources", at = @At("TAIL"))
	private void wellplaced$propagatePartLight(ChunkPos pos, CallbackInfo ci) {
		if (this.chunkSource.getChunkForLighting(pos.x(), pos.z()) instanceof PartHolder holder) {
			holder.wellplaced$parts().ForEach((partPos, cell) -> {
				int emission = cell.LightEmission();
				if (emission > 0) {
					boolean isEmptyShape = isEmptyShape(this.getState(partPos));
					this.enqueueIncrease(partPos.asLong(), LightEngine.QueueEntry.increaseLightFromEmission(emission, isEmptyShape));
				}
			});
		}
	}
}
