package dev.wellplaced.part;

import dev.wellplaced.rules.Feature;
import dev.wellplaced.rules.Rules;
import dev.wellplaced.rules.RuleSet;
import dev.wellplaced.slab.VerticalSlabBlock;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The height of a normal block that is being placed on or below a slab. While a seat is in use, the block and its other halves, for example
 * the upper half of a door, are placed at that height.
 *
 * @param pos the block space of the block
 * @param block the placed block
 * @param shift the distance from the normal place in sixteenths of a block
 * @param support the direction to the block that carries it
 */
public record Seat(Thread thread, BlockPos pos, Block block, Vec3i shift, Direction support) {
	/** The height of a slab in sixteenths of a block. */
	public static final int HALF = 8;

	private static final double TOLERANCE = 1.0E-6;

	/** Runs the action while blocks are placed at the height, which leads to the slab that carries or holds them. */
	public static <T> T Use(Level level, BlockPos pos, Block block, int height, Supplier<T> action) {
		return Use(level, pos, block, new Vec3i(0, height, 0), height < 0 ? Direction.DOWN : Direction.UP, action);
	}

	/** Runs the action while blocks are placed away from their normal place. */
	public static <T> T Use(Level level, BlockPos pos, Block block, Vec3i shift, Direction support, Supplier<T> action) {
		FocusHolder holder = (FocusHolder) level;
		Seat previous = holder.wellplaced$seat();
		holder.wellplaced$setSeat(new Seat(Thread.currentThread(), pos.immutable(), block, shift, support));
		try {
			return action.get();
		} finally {
			holder.wellplaced$setSeat(previous);
		}
	}

	/** Returns the seat of the calling thread, or null. */
	public static @Nullable Seat Active(Level level) {
		Seat seat = ((FocusHolder) level).wellplaced$seat();
		return seat != null && seat.thread == Thread.currentThread() ? seat : null;
	}

	/** Returns the place of the state if it is about to be placed with this seat, or null. */
	public @Nullable Part PlaceOf(BlockPos other, BlockState state) {
		boolean isSeated = !state.isAir() && (other.equals(this.pos) || state.is(this.block));
		return isSeated ? new Part(0, this.support, this.shift, state) : null;
	}

	/**
	 * Finds the height at which the block touches what was clicked. A block that needs a floor always goes down to the slab.
	 *
	 * @param isReplacing whether the block takes the place of the clicked one, for example of snow
	 */
	public static int Find(Level level, BlockPos pos, BlockState state, Direction face, boolean isReplacing) {
		RuleSet rules = Rules.Of(level);
		VoxelShape outline = SmallBlocks.Outline(state);
		boolean isStacked = state.getBlock() instanceof SlabBlock || state.getBlock() instanceof VerticalSlabBlock || Block.isShapeFullBlock(outline);
		if (outline.isEmpty()
			|| !rules.IsEnabled(isStacked ? Feature.SLAB_STACKING : Feature.SLAB_SEATING)
			|| rules.blocked().Matches(state)
			|| rules.blocked().Matches(PartStorage.MainBlock(level, pos.below()))
			|| IsForbiddenMix(level, pos, state, face)) {
			return 0;
		}

		if (face.getAxis().isVertical() && IsOnLowered(level, pos, face)) {
			return -face.getStepY() * HALF;
		}

		if (face == Direction.DOWN && outline.max(Direction.Axis.Y) >= 1.0 - TOLERANCE && IsHalfFree(level, pos, Direction.UP, true)) {
			return HALF;
		}

		boolean isForFloor = face == Direction.UP || isReplacing || NeedsFloor(level, pos, state);
		if (isForFloor && outline.min(Direction.Axis.Y) <= TOLERANCE && IsHalfFree(level, pos, Direction.DOWN, true)) {
			boolean fits = !(state.getBlock() instanceof BedBlock) || IsHalfFree(level, pos.relative(state.getValue(BedBlock.FACING)), Direction.DOWN, false);
			return fits ? -HALF : 0;
		}

		return face == Direction.UP ? 0 : NextTo(level, pos, face);
	}

	/** Whether the block goes on one that ends in the middle of its block space, for example on a fence that stands on a slab. */
	private static boolean IsOnLowered(Level level, BlockPos pos, Direction face) {
		BlockPos clicked = pos.relative(face.getOpposite());
		Part moved = PartStorage.PlacedMain(level, clicked, PartStorage.MainBlock(level, clicked));
		return moved != null
			&& !SmallBlocks.CanShare(moved.state())
			&& moved.shift().getY() == -face.getStepY() * HALF
			&& moved.EndsAt(face)
			&& IsHalfFree(level, pos, face.getOpposite(), false);
	}

	/** Two slabs without a gap look like a mixed block, so the rule for mixed blocks also applies to them. */
	private static boolean IsForbiddenMix(Level level, BlockPos pos, BlockState state, Direction face) {
		return state.getBlock() instanceof SlabBlock
			&& face.getAxis().isVertical()
			&& PartSlots.IsLyingHalf(PartStorage.MainBlock(level, pos.relative(face.getOpposite())))
			&& !Rules.Of(level).IsEnabled(Feature.MIXED_SLABS);
	}

	/**
	 * Returns the shift of a large block on the end of a small one that reaches out of its block space, for example of a chain on a slab. A
	 * fence stays in line with it if it is in the middle of a half. The shift is zero if no such end was clicked.
	 */
	public static Vec3i OnItem(Level level, BlockPos pos, Block block, Direction face, Vec3 click) {
		int height = face.getStepY() * HALF;
		boolean isInMiddle = Math.abs(click.y() - pos.getY() - 0.5) < TOLERANCE;
		if (height == 0 || !isInMiddle || !Rules.Of(level).IsEnabled(Feature.SLAB_SEATING) || !IsHalfFree(level, pos, face, false)) {
			return Vec3i.ZERO;
		}

		return PartStorage.Items(level, pos.relative(face.getOpposite())).stream()
			.filter(item -> item.shift().getY() == height && item.EndsAt(face))
			.filter(item -> item.state().isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, face, SupportType.CENTER))
			.findFirst()
			.map(item -> SmallBlocks.IsRow(block) && RowShape.IsInHalf(item.shift()) ? item.shift() : new Vec3i(0, height, 0))
			.orElse(Vec3i.ZERO);
	}

	/** Whether the block cannot stay in the air, for example a rail or a carpet. */
	private static boolean NeedsFloor(Level level, BlockPos pos, BlockState state) {
		return !PartFocus.Pretend(level, pos.below(), Blocks.AIR.defaultBlockState(), () -> state.canSurvive(level, pos));
	}

	/** Takes over the height of the clicked block if there is nothing else in the way. */
	private static int NextTo(Level level, BlockPos pos, Direction face) {
		BlockPos clicked = pos.relative(face.getOpposite());
		Part moved = PartStorage.PlacedMain(level, clicked, PartStorage.MainBlock(level, clicked));
		int height = moved == null ? 0 : moved.shift().getY();
		boolean isHalf = Math.abs(height) == HALF && !SmallBlocks.CanShare(moved.state());
		return isHalf && IsHalfFree(level, pos, height < 0 ? Direction.DOWN : Direction.UP, false) ? height : 0;
	}

	/** Whether the near half of the neighboring block space is empty. The far half may have to contain a slab, lying or upright. */
	private static boolean IsHalfFree(Level level, BlockPos pos, Direction direction, boolean needsSlab) {
		VoxelShape solid = Spaces.Solid(level, pos.relative(direction));
		int far = new Surface(direction, 0).QuadrantsOf(Octants.Filled(solid));
		int near = new Surface(direction, 1).QuadrantsOf(Octants.Touched(solid));
		return near == 0 && (far != 0 || !needsSlab);
	}

	/** Returns the state that must be shown below or above a moved block, so the vanilla check for the support is right, or null. */
	static @Nullable BlockState SupportView(Level level, BlockPos pos, Part part) {
		boolean isHalf = Math.abs(part.shift().getY()) == HALF;
		BlockPos supportPos = pos.relative(part.support());
		BlockState support = PartStorage.MainBlock(level, supportPos);
		return isHalf && !Block.isShapeFullBlock(SmallBlocks.Outline(support)) && IsHalfCarrying(level, supportPos, part.support())
			? Blocks.STONE.defaultBlockState()
			: null;
	}

	/** Whether the half of the block next to the support direction is completely filled. */
	private static boolean IsHalfCarrying(Level level, BlockPos supportPos, Direction support) {
		return new Surface(support, 0).QuadrantsOf(Octants.Filled(Spaces.Main(level, supportPos))) == Surface.ALL_QUADRANTS;
	}
}
