package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.wellplaced.part.Part;
import dev.wellplaced.part.PartFocus;
import dev.wellplaced.part.PartStorage;
import dev.wellplaced.part.Rows;
import dev.wellplaced.part.Stacks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.redstone.NeighborUpdater;
import net.minecraft.world.level.ScheduledTickAccess;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Mixin;

/** Lets parts react to changes of neighboring blocks. */
@Mixin(NeighborUpdater.class)
interface NeighborUpdaterMixin {
	/** A small main block may also be carried by a block that is not in the middle. */
	@WrapOperation(
		method = "executeShapeUpdate",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;updateShape(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/world/level/ScheduledTickAccess;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/util/RandomSource;)Lnet/minecraft/world/level/block/state/BlockState;")
	)
	private static BlockState wellplaced$updateMain(
		BlockState state,
		LevelReader reader,
		ScheduledTickAccess ticks,
		BlockPos pos,
		Direction direction,
		BlockPos neighborPos,
		BlockState neighborState,
		RandomSource random,
		Operation<BlockState> original
	) {
		Part main = reader instanceof ServerLevel level ? PartStorage.PlacedMain(level, pos, state) : null;
		return main == null
			? original.call(state, reader, ticks, pos, direction, neighborPos, neighborState, random)
			: Stacks.UpdateShape((ServerLevel) reader, pos, main, direction, neighborState);
	}

	@Inject(method = "executeShapeUpdate", at = @At("TAIL"))
	private static void wellplaced$updateParts(
		LevelAccessor accessor,
		Direction direction,
		BlockPos pos,
		BlockPos neighborPos,
		BlockState neighborState,
		@Block.UpdateFlags int flags,
		int limit,
		CallbackInfo ci
	) {
		if (!(accessor instanceof ServerLevel level) || PartFocus.At(level, pos) != null) {
			return;
		}

		PartFocus.ForEach(level, pos, PartStorage.Cell(level, pos).Parts(), state -> {
			Part part = PartFocus.At(level, pos).PartFor(state);
			BlockState updated = Stacks.UpdateShape(level, pos, part, direction, neighborState);
			Block.updateOrDestroy(state, updated, level, pos, flags, limit);
		});
		if (!PartStorage.Cell(level, pos).IsEmpty()) {
			Rows.Refresh(level, pos);
		}
	}
}
