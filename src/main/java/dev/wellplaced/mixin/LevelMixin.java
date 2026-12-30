package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.wellplaced.part.FocusHolder;
import dev.wellplaced.part.MainBlockEvents;
import dev.wellplaced.part.PartCell;
import dev.wellplaced.part.PartFocus;
import dev.wellplaced.part.PartStorage;
import dev.wellplaced.part.Rows;
import dev.wellplaced.part.Seat;
import dev.wellplaced.part.SmallBlocks;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Redirects block access at the focused position to the focused part. The low priority keeps this inside of the mixins of other
 * mods, so that mods that protect areas are also asked about parts.
 */
@Mixin(value = Level.class, priority = 900)
abstract class LevelMixin implements FocusHolder {
	@Unique
	private @Nullable PartFocus wellplaced$focus;
	@Unique
	private @Nullable Seat wellplaced$seat;
	@Unique
	private @Nullable Set<BlockPos> wellplaced$postponed;
	@Unique
	private boolean wellplaced$isChanging;

	@Override
	public @Nullable PartFocus wellplaced$focus() {
		return this.wellplaced$focus;
	}

	@Override
	public void wellplaced$setFocus(@Nullable PartFocus focus) {
		this.wellplaced$focus = focus;
	}

	@Override
	public @Nullable Seat wellplaced$seat() {
		return this.wellplaced$seat;
	}

	@Override
	public void wellplaced$setSeat(@Nullable Seat seat) {
		this.wellplaced$seat = seat;
	}

	@Override
	public @Nullable Set<BlockPos> wellplaced$postponed() {
		return this.wellplaced$postponed;
	}

	@Override
	public void wellplaced$setPostponed(@Nullable Set<BlockPos> positions) {
		this.wellplaced$postponed = positions;
	}

	@Override
	public boolean wellplaced$isChanging() {
		return this.wellplaced$isChanging;
	}

	@ModifyReturnValue(method = "getBlockState", at = @At("RETURN"))
	private BlockState wellplaced$showPart(BlockState original, BlockPos pos) {
		if (this.wellplaced$focus == null) {
			return original;
		}

		PartFocus focus = PartFocus.At(this, pos);
		return focus == null ? original : focus.State();
	}

	@WrapMethod(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z")
	private boolean wellplaced$changePart(BlockPos pos, BlockState state, int flags, int limit, Operation<Boolean> original) {
		PartFocus focus = PartFocus.Active(this);
		if (focus == null) {
			PartCell before = PartStorage.Cell((Level) (Object) this, pos);
			boolean wasChanging = this.wellplaced$isChanging;
			boolean isChanged;
			this.wellplaced$isChanging = true;
			try {
				isChanged = original.call(pos, state, flags, limit);
			} finally {
				this.wellplaced$isChanging = wasChanging;
			}

			if (isChanged && (Object) this instanceof ServerLevel level) {
				MainBlockEvents.AfterChange(level, pos, before);
				if ((flags & Block.UPDATE_KNOWN_SHAPE) == 0 && (!before.IsEmpty() || SmallBlocks.IsRow(state.getBlock()))) {
					Rows.RefreshAround(level, pos);
				}
			}

			return isChanged;
		}

		if (PartFocus.At(this, pos) != null) {
			return focus.SetState(state, flags, limit);
		}

		// Neighbor updates caused by other blocks must reach the main block, not the part.
		return PartFocus.Suspend((Level) (Object) this, () -> this.wellplaced$changePart(pos, state, flags, limit, original));
	}
}
