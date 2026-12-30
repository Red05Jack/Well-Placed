package dev.wellplaced.part;

import dev.wellplaced.rules.Feature;
import dev.wellplaced.rules.Rules;
import dev.wellplaced.rules.RuleSet;
import dev.wellplaced.slab.VerticalSlabBlock;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Decides where a click with a fence or a similar block leads. */
public final class RowTargets {
	private static final double SURFACE_NUDGE = 1.0E-3;

	private RowTargets() {
	}

	/** Returns the fence that was hit, or null if something else was hit. */
	public static @Nullable Part RowAt(Level level, BlockHitResult hit) {
		int slot = PartSlots.PartSlotAt(level, hit);
		Part part = slot == PartSlots.NONE ? Rows.Main(level, hit.getBlockPos()) : PartStorage.Cell(level, hit.getBlockPos()).PartIn(slot);
		return part != null && part.IsRow() ? part : null;
	}

	/**
	 * Returns the place for a second row, or for the continuation of a row that is not in the middle. Without a place, the block is placed
	 * normally. The side of a single post and the end of a row lead to the next block space, as in the normal game.
	 */
	static List<PlaceTarget> At(Level level, BlockHitResult hit, BlockState placed) {
		RuleSet rules = Rules.Of(level);
		Direction face = hit.getDirection();
		Vec3 outside = hit.getLocation().add(face.getUnitVec3().scale(SURFACE_NUDGE));
		BlockPos host = BlockPos.containing(outside);
		if (!rules.IsEnabled(Feature.FENCE_ROWS)
			|| rules.blocked().Matches(placed)
			|| rules.blocked().Matches(PartStorage.MainBlock(level, hit.getBlockPos()))
			|| rules.blocked().Matches(PartStorage.MainBlock(level, host))) {
			return List.of();
		}

		Part clicked = RowAt(level, hit);
		if (clicked != null && (face.getAxis().isVertical() || !IsSide(clicked.state(), face))) {
			return Continue(level, hit, clicked, placed);
		}

		Vec3 point = outside.subtract(Vec3.atLowerCornerOf(host));
		return CanShareWithRow(level, host) ? List.of(TargetIn(level, host, point, null, face)) : List.of();
	}

	/** Whether the face looks away from the arms of the fence. */
	private static boolean IsSide(BlockState state, Direction face) {
		Direction side = face.getClockWise();
		boolean runsAlong = RowShape.IsConnected(state, side) || RowShape.IsConnected(state, side.getOpposite());
		return runsAlong && !(state.getBlock() instanceof FenceGateBlock && RowShape.IsConnected(state, face));
	}

	/** Continues a moved row in a straight line. */
	private static List<PlaceTarget> Continue(Level level, BlockHitResult hit, Part clicked, BlockState placed) {
		BlockPos next = hit.getBlockPos().relative(hit.getDirection());
		boolean isFree = PartSlots.IsOpen(PartStorage.MainBlock(level, next)) || CanShareWithRow(level, next);
		if (!RowShape.IsMoved(clicked.shift()) || !isFree) {
			return List.of();
		}

		int height = PartSlots.IsOpen(PartStorage.MainBlock(level, next)) ? Seat.Find(level, next, placed, hit.getDirection(), false) : 0;
		Direction.Axis along = hit.getDirection().getAxis();
		Vec3i shift = new Vec3i(clicked.shift().getX(), height, clicked.shift().getZ());
		if (along.isHorizontal()) {
			shift = shift.relative(along, -shift.get(along));
		}

		if (!RowShape.IsMoved(shift)) {
			return List.of();
		}

		Vec3 point = Vec3.atCenterOf(Vec3i.ZERO).add(Vec3.atLowerCornerOf(shift).scale(1.0 / 16.0));
		return List.of(TargetIn(level, next, point, shift, null));
	}

	/** Whether there can be room for a fence next to the blocks in the space. */
	private static boolean CanShareWithRow(Level level, BlockPos pos) {
		BlockState main = PartStorage.MainBlock(level, pos);
		boolean isSmall = SmallBlocks.CanShare(main) && Rules.Of(level).IsEnabled(Feature.SMALL_BLOCKS);
		return isSmall || SmallBlocks.IsRow(main.getBlock()) || main.getBlock() instanceof VerticalSlabBlock;
	}

	/** Returns the target for a fence in the block space. Without a shift, any place is fine. */
	private static PlaceTarget TargetIn(Level level, BlockPos pos, Vec3 point, @Nullable Vec3i shift, @Nullable Direction side) {
		int blocked = Octants.Touched(PartSlots.BlockingShape(level, pos));
		PlaceTarget.Stack stack = shift == null ? null : new PlaceTarget.Stack(0, shift);
		return new PlaceTarget(pos, new Surface(Direction.DOWN, 0), point, blocked, Surface.ALL_QUADRANTS, stack, side);
	}
}
