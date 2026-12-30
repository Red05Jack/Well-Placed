package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.wellplaced.part.ChunkParts;
import dev.wellplaced.part.LightView;
import dev.wellplaced.part.MainBlockEvents;
import dev.wellplaced.part.PartCell;
import dev.wellplaced.part.PartHolder;
import dev.wellplaced.part.PartMap;
import dev.wellplaced.part.PartStorage;
import dev.wellplaced.part.Seat;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Publishes the attached parts to other threads and reacts to changes of the parts and the main block. */
@Mixin(LevelChunk.class)
abstract class LevelChunkMixin implements PartHolder {
	@Shadow
	@Final
	private Level level;

	@Unique
	private volatile @Nullable PartMap wellplaced$parts;

	@Override
	public PartMap wellplaced$parts() {
		PartMap parts = this.wellplaced$parts;
		if (parts != null) {
			return parts;
		}

		// Fabric does not report attachments that were read from disk.
		ChunkParts loaded = ((LevelChunk) (Object) this).getAttached(PartStorage.TYPE);
		if (loaded == null) {
			return PartMap.EMPTY;
		}

		parts = loaded.Map();
		this.wellplaced$parts = parts;
		return parts;
	}

	@Override
	public void wellplaced$showCell(BlockPos pos, PartCell cell) {
		PartMap oldMap = this.wellplaced$parts();
		this.wellplaced$parts = oldMap.With(pos, cell);
		this.wellplaced$onCellChanged(pos, oldMap.Get(pos.asLong()), cell);
	}

	@Inject(
		method = "<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/world/level/chunk/UpgradeData;Lnet/minecraft/world/ticks/LevelChunkTicks;Lnet/minecraft/world/ticks/LevelChunkTicks;J[Lnet/minecraft/world/level/chunk/LevelChunkSection;Lnet/minecraft/world/level/chunk/LevelChunk$PostLoadProcessor;Lnet/minecraft/world/level/levelgen/blending/BlendingData;)V",
		at = @At("TAIL")
	)
	private void wellplaced$listen(CallbackInfo ci) {
		((LevelChunk) (Object) this).onAttachedSet(PartStorage.TYPE).register(
			(oldParts, newParts) -> this.wellplaced$showAll(newParts == null ? PartMap.EMPTY : newParts.Map())
		);
	}

	@Unique
	private void wellplaced$showAll(PartMap newMap) {
		PartMap oldMap = this.wellplaced$parts == null ? PartMap.EMPTY : this.wellplaced$parts;
		this.wellplaced$parts = newMap;
		oldMap.ForEach((pos, cell) -> {
			if (newMap.Get(pos.asLong()).IsEmpty()) {
				this.wellplaced$onCellChanged(pos, cell, PartCell.EMPTY);
			}
		});
		newMap.ForEach((pos, cell) -> {
			PartCell oldCell = oldMap.Get(pos.asLong());
			if (!cell.equals(oldCell)) {
				this.wellplaced$onCellChanged(pos, oldCell, cell);
			}
		});
	}

	@Unique
	private void wellplaced$onCellChanged(BlockPos pos, PartCell oldCell, PartCell newCell) {
		if (oldCell.LightEmission() != newCell.LightEmission()) {
			this.level.getChunkSource().getLightEngine().checkBlock(pos);
		}

		if (LightView.HasChanged(oldCell, newCell)) {
			for (BlockPos changed : List.of(pos, pos.above(), pos.below())) {
				this.level.getChunkSource().getLightEngine().checkBlock(changed);
			}
		}

		if (this.level.isClientSide()) {
			BlockState main = ((LevelChunk) (Object) this).getBlockState(pos);
			this.level.sendBlockUpdated(pos, main, main, Block.UPDATE_ALL_IMMEDIATE);
		}
	}

	@ModifyReturnValue(method = "setBlockState", at = @At("RETURN"))
	private @Nullable BlockState wellplaced$dropUnsupportedParts(@Nullable BlockState oldState, BlockPos pos, BlockState state, int flags) {
		if (oldState != null && this.level instanceof ServerLevel serverLevel && (!this.wellplaced$parts().IsEmpty() || Seat.Active(this.level) != null)) {
			MainBlockEvents.OnChanged(serverLevel, pos, oldState, state, flags);
		}

		if (oldState != null && this.level.isClientSide()) {
			MainBlockEvents.OnChangedOnClient(this.level, pos, oldState, state);
		}

		return oldState;
	}
}
