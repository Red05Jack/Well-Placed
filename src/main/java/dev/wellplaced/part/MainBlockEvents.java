package dev.wellplaced.part;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.function.Supplier;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.FluidState;
import org.jspecify.annotations.Nullable;

/** Decides what happens to the parts when the main block changes. */
public final class MainBlockEvents {
	private static final @Block.UpdateFlags int PROMOTION_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;

	private MainBlockEvents() {
	}

	/** Drops the parts that the new main block cannot hold. Called while the chunk changes. */
	public static void OnChanged(ServerLevel level, BlockPos pos, BlockState oldMain, BlockState main, @Block.UpdateFlags int flags) {
		TakeSeat(level, pos, oldMain, main);
		PartCell cell = PartStorage.Cell(level, pos);
		if (cell.IsEmpty()) {
			return;
		}

		if (!((FocusHolder) level).wellplaced$isChanging() && !main.is(oldMain.getBlock())) {
			// Tools for large edits, for example, replace the whole block space and expect nothing to remain or to drop.
			PartStorage.SetCell(level, pos, PartCell.EMPTY);
			return;
		}

		if (IsRetracting(cell, main)) {
			return;
		}

		PartCell remaining;
		if (IsVacant(main)) {
			// Water that flows in washes everything away, but water that remains of a removed block does not.
			boolean isRemoved = main.isAir() || oldMain.getFluidState().getType() == main.getFluidState().getType();
			remaining = cell.Filter(part -> isRemoved && Stacks.IsAtBorder(level, pos, part));
		} else {
			remaining = cell.Filter(part -> PartSlots.CanKeep(level, pos, main, part));
			remaining = remaining.WithMain(PlaceAfter(cell.Main(), oldMain, main));
		}

		List<Part> kept = remaining.Parts();
		PartStorage.SetCell(level, pos, remaining);
		cell.Parts().stream().filter(part -> !kept.contains(part)).forEach(part -> Drop(level, pos, part, flags));
	}

	/** Keeps the local view of a client right until the data of the server arrives. */
	public static void OnChangedOnClient(Level level, BlockPos pos, BlockState oldMain, BlockState main) {
		TakeSeat(level, pos, oldMain, main);
		PartCell cell = PartStorage.Cell(level, pos);
		Part place = cell.Main();
		if (place != null && place.state().is(oldMain.getBlock()) && !main.is(oldMain.getBlock()) && !main.is(Blocks.MOVING_PISTON)) {
			PartStorage.SetCell(level, pos, cell.WithMain(PlaceAfter(place, oldMain, main)));
		}
	}

	/** Returns the place of the new main block. A block that turns into a similar one, such as copper that oxidizes, stays where it is. */
	private static @Nullable Part PlaceAfter(@Nullable Part place, BlockState oldMain, BlockState main) {
		if (place == null || place.state().is(main.getBlock())) {
			return place;
		}

		boolean isTransformed = place.state().is(oldMain.getBlock())
			&& !IsVacant(main)
			&& !main.is(Blocks.MOVING_PISTON)
			&& SmallBlocks.IsRow(main.getBlock()) == SmallBlocks.IsRow(oldMain.getBlock())
			&& SmallBlocks.CanShare(main) == SmallBlocks.CanShare(oldMain);
		return isTransformed ? place.WithState(main) : null;
	}

	/** Stores the height of a block that is being placed on a slab. */
	private static void TakeSeat(Level level, BlockPos pos, BlockState oldMain, BlockState main) {
		Seat seat = Seat.Active(level);
		Part place = seat == null || main.is(oldMain.getBlock()) || SmallBlocks.CanShare(main) ? null : seat.PlaceOf(pos, main);
		if (place != null) {
			PartStorage.SetCell(level, pos, PartStorage.Cell(level, pos).WithMain(place));
		}
	}

	/**
	 * Completes a change of the main block after the level has handled it.
	 *
	 * @param before the data before the change
	 */
	public static void AfterChange(ServerLevel level, BlockPos pos, PartCell before) {
		TellDistantNeighbors(level, pos, before.Main());
		if (PartStorage.Cell(level, pos).IsEmpty()) {
			return;
		}

		if (!IsVacant(PartStorage.MainBlock(level, pos))) {
			SpreadWater(level, pos);
			return;
		}

		Set<BlockPos> postponed = ((FocusHolder) level).wellplaced$postponed();
		if (postponed == null) {
			Promote(level, pos);
		} else {
			postponed.add(pos.immutable());
		}
	}

	/** A block that reached into the space above or below also carried the blocks around that space. */
	private static void TellDistantNeighbors(ServerLevel level, BlockPos pos, @Nullable Part place) {
		boolean isGone = place != null && !PartStorage.MainBlock(level, pos).is(place.state().getBlock());
		if (isGone && Math.abs(place.shift().getY()) == Seat.HALF) {
			BlockPos reached = place.shift().getY() < 0 ? pos.below() : pos.above();
			PartStorage.MainBlock(level, reached).updateNeighbourShapes(level, reached, Block.UPDATE_CLIENTS);
		}
	}

	/**
	 * Runs an action that may remove the main block and then put something else there, such as a growing tree. Parts only take over the
	 * place of the main block when the action is complete.
	 */
	public static <T> T Postpone(ServerLevel level, Supplier<T> action) {
		FocusHolder holder = (FocusHolder) level;
		if (holder.wellplaced$postponed() != null) {
			return action.get();
		}

		Set<BlockPos> postponed = new LinkedHashSet<>();
		holder.wellplaced$setPostponed(postponed);
		try {
			return action.get();
		} finally {
			holder.wellplaced$setPostponed(null);
			postponed.forEach(pos -> Promote(level, pos));
		}
	}

	/** Turns the first remaining part into the main block. Nothing moves, so the neighbors do not have to know. */
	public static void Promote(Level level, BlockPos pos) {
		if (!IsVacant(PartStorage.MainBlock(level, pos))) {
			return;
		}

		if (level instanceof ServerLevel serverLevel) {
			for (Part part : PartStorage.Cell(level, pos).Parts()) {
				if (!PartFocus.Call(level, pos, part.Slot(), () -> part.state().canSurvive(level, pos))) {
					PartFocus.Run(serverLevel, pos, part.Slot(), () -> level.destroyBlock(pos, true));
				}
			}
		}

		PartCell cell = PartStorage.Cell(level, pos);
		if (cell.Parts().isEmpty()) {
			PartStorage.SetCell(level, pos, cell.WithMain(null));
			return;
		}

		Part first = Collections.max(cell.Parts(), Comparator.comparingInt(part -> SmallBlocks.Priority(part.state())));
		boolean isNormal = first.shift().equals(Vec3i.ZERO) && !SmallBlocks.CanShare(first.state());
		PartStorage.SetCell(level, pos, cell.Filter(part -> part != first).WithMain(isNormal ? null : first));
		PartFocus.Suspend(level, () -> level.setBlock(pos, first.state(), PROMOTION_FLAGS));
		if (level instanceof ServerLevel serverLevel) {
			Rows.RefreshAround(serverLevel, pos);
		}
	}

	/** Lets the most important block of a shared space be the main block. Nothing moves, so the neighbors do not have to know. */
	static void SortByPriority(ServerLevel level, BlockPos pos) {
		PartCell cell = PartStorage.Cell(level, pos);
		Part main = PartStorage.MainPart(level, pos, cell);
		if (main == null || main.octants() == 0 || cell.Parts().isEmpty()) {
			return;
		}

		Part first = Collections.max(cell.Parts(), Comparator.comparingInt(part -> SmallBlocks.Priority(part.state())));
		if (SmallBlocks.Priority(first.state()) <= SmallBlocks.Priority(main.state())) {
			return;
		}

		List<Part> others = new ArrayList<>(cell.Parts());
		others.remove(first);
		others.add(main);
		PartStorage.SetCell(level, pos, cell.WithParts(others).WithMain(first));
		PartFocus.Suspend(level, () -> level.setBlock(pos, first.state(), PROMOTION_FLAGS));
		Rows.RefreshAround(level, pos);
	}

	/** Drops all parts, for example because a piston crushes the block space. */
	public static void DropAll(ServerLevel level, BlockPos pos) {
		PartCell cell = PartStorage.Cell(level, pos);
		if (!cell.Parts().isEmpty()) {
			PartStorage.SetCell(level, pos, cell.WithParts(List.of()));
			cell.Parts().forEach(part -> Drop(level, pos, part, Block.UPDATE_ALL));
		}
	}

	/** Whether the main block is a piston that pulls its head in. It shows a moving block meanwhile, but it stays where it is. */
	private static boolean IsRetracting(PartCell cell, BlockState main) {
		return main.is(Blocks.MOVING_PISTON) && cell.Main() != null && cell.Main().state().getBlock() instanceof PistonBaseBlock;
	}

	/** Whether the main block is gone. */
	private static boolean IsVacant(BlockState main) {
		return main.isAir() || main.getBlock() instanceof LiquidBlock;
	}

	/** Drops a part that was already removed from the cell. */
	private static void Drop(ServerLevel level, BlockPos pos, Part part, @Block.UpdateFlags int flags) {
		if ((flags & Block.UPDATE_SUPPRESS_DROPS) == 0) {
			Block.dropResources(part.state(), level, pos);
		}

		if ((flags & Block.UPDATE_NEIGHBORS) != 0) {
			part.state().affectNeighborsAfterRemoval(level, pos, false);
		}
	}

	/** Makes all parts as wet as the main block. Parts that cannot stand in water drop. */
	private static void SpreadWater(ServerLevel level, BlockPos pos) {
		boolean isWet = IsWater(PartStorage.MainBlock(level, pos).getFluidState());
		for (Part part : PartStorage.Cell(level, pos).Parts()) {
			BlockState state = part.state();
			if (IsWater(state.getFluidState()) == isWet) {
				continue;
			}

			PartFocus.Run(level, pos, part.Slot(), () -> {
				if (isWet && state.getBlock() instanceof LiquidBlockContainer container && state.hasProperty(BlockStateProperties.WATERLOGGED)) {
					container.placeLiquid(level, pos, state, Fluids.WATER.defaultFluidState());
				} else if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
					level.setBlockAndUpdate(pos, state.setValue(BlockStateProperties.WATERLOGGED, isWet));
				} else {
					level.destroyBlock(pos, true);
				}
			});
		}
	}

	/** Whether the fluid is flowing or still water. */
	private static boolean IsWater(FluidState fluid) {
		return fluid.is(Fluids.WATER);
	}
}
