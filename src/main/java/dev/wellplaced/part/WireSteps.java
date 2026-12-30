package dev.wellplaced.part;

import java.util.Arrays;
import java.util.function.ToIntBiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Redstone dust on slabs and stairs. Dust that lies half a block higher or lower is connected in both directions, unlike dust on upper
 * slabs. All heights are sixteenths of a block above the floor of the block space of the dust.
 */
public final class WireSteps {
	private static final int BLOCK = 16;
	private static final int NOTHING = Integer.MIN_VALUE;
	private static final int DUST_START = 3;
	private static final int DUST_END = 13;

	private WireSteps() {
	}

	/** Whether the state is a stair whose steps look upwards. */
	public static boolean IsStair(BlockState state) {
		return state.getBlock() instanceof StairBlock && state.getValue(StairBlock.HALF) == Half.BOTTOM;
	}

	/** Whether the dust is connected to dust on a slab or stair next to it, although it is one block space higher. */
	public static boolean LeadsUp(Level level, BlockPos pos, Direction direction) {
		BlockPos step = pos.relative(direction);
		BlockPos next = step.above();
		if (!level.getBlockState(next).is(Blocks.REDSTONE_WIRE)) {
			return false;
		}

		BlockPos above = pos.above();
		boolean isOnStep = IsStair(level.getBlockState(step)) || HeightOf(level, next) == -Seat.HALF;
		return isOnStep && !level.getBlockState(above).isRedstoneConductor(level, above);
	}

	/** Returns the signal that comes down from dust on slabs and stairs next to the dust. The function reads the signal of a dust. */
	public static int SignalFromAbove(Level level, BlockPos pos, ToIntBiFunction<BlockPos, BlockState> signalOf) {
		int strongest = 0;
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			if (LeadsUp(level, pos, direction)) {
				BlockPos next = pos.relative(direction).above();
				strongest = Math.max(strongest, signalOf.applyAsInt(next, level.getBlockState(next)) - 1);
			}
		}

		return strongest;
	}

	/** Returns the height of the floor in each quadrant. Bit 0 of the index is the positive half of the x axis, and bit 1 of the z axis. */
	public static int[] Floor(Level level, BlockPos pos) {
		int height = HeightOf(level, pos);
		int[] floor = {height, height, height, height};
		BlockState below = PartStorage.MainBlock(level, pos.below());
		if (IsStair(below)) {
			int filled = Octants.Filled(SmallBlocks.Outline(below));
			Surface top = new Surface(Direction.UP, 0);
			for (int quadrant = 0; quadrant < Surface.QUADRANTS; quadrant++) {
				floor[quadrant] -= (filled & 1 << top.Octant(quadrant, 0)) == 0 ? Seat.HALF : 0;
			}
		}

		return floor;
	}

	/** Returns the two quadrants at the border in the direction. The one on the negative side comes first. */
	public static int[] QuadrantsAt(Direction direction) {
		int bit = direction.getAxis() == Direction.Axis.X ? 1 : 2;
		int first = direction.getAxisDirection() == Direction.AxisDirection.POSITIVE ? bit : 0;
		return new int[] {first, first | 3 - bit};
	}

	/** Returns the heights up to which the dust climbs at the two halves of the border. Without a climb, this is the floor. */
	public static int[] ClimbsAt(Level level, BlockPos pos, BlockState state, Direction direction) {
		int[] floor = Floor(level, pos);
		int[] own = QuadrantsAt(direction);
		int[] opposite = QuadrantsAt(direction.getOpposite());
		BlockPos next = pos.relative(direction);
		int[] climbs = new int[own.length];
		for (int half = 0; half < own.length; half++) {
			int target = switch (state.getValue(RedstoneWireBlock.PROPERTY_BY_DIRECTION.get(direction))) {
				case UP -> IsDust(level, next.above()) ? BLOCK + Floor(level, next.above())[opposite[half]] : BLOCK;
				case SIDE -> HeightBeside(level, next, opposite[half]);
				case NONE -> NOTHING;
			};
			climbs[half] = Math.max(target, floor[own[half]]);
		}

		return climbs;
	}

	/** Whether the dust looks the same as in the normal game. */
	public static boolean IsPlain(Level level, BlockPos pos, BlockState state) {
		if (Arrays.stream(Floor(level, pos)).anyMatch(height -> height != 0)) {
			return false;
		}

		return Direction.Plane.HORIZONTAL.stream().allMatch(direction -> {
			boolean isUp = state.getValue(RedstoneWireBlock.PROPERTY_BY_DIRECTION.get(direction)) == RedstoneSide.UP;
			return Arrays.stream(ClimbsAt(level, pos, state, direction)).allMatch(height -> height == (isUp ? BLOCK : 0));
		});
	}

	/** Returns the state without climbs. */
	public static BlockState Flatten(BlockState state) {
		BlockState flat = state;
		for (EnumProperty<RedstoneSide> side : RedstoneWireBlock.PROPERTY_BY_DIRECTION.values()) {
			flat = flat.getValue(side) == RedstoneSide.UP ? flat.setValue(side, RedstoneSide.SIDE) : flat;
		}

		return flat;
	}

	/** Returns the hitbox of the dust, which follows all steps. */
	public static VoxelShape Outline(Level level, BlockPos pos, BlockState state) {
		VoxelShape flat = SmallBlocks.Outline(Flatten(state));
		int[] floor = Floor(level, pos);
		VoxelShape outline = Shapes.empty();
		for (int quadrant = 0; quadrant < Surface.QUADRANTS; quadrant++) {
			double x = (quadrant & 1) * 0.5;
			double z = (quadrant >> 1) * 0.5;
			VoxelShape piece = Shapes.join(flat, Shapes.box(x, 0.0, z, x + 0.5, 1.0, z + 0.5), BooleanOp.AND);
			outline = Shapes.or(outline, piece.move(0.0, (double) floor[quadrant] / BLOCK, 0.0));
		}

		for (Direction direction : Direction.Plane.HORIZONTAL) {
			int[] quadrants = QuadrantsAt(direction);
			int[] climbs = ClimbsAt(level, pos, state, direction);
			for (int half = 0; half < climbs.length; half++) {
				if (climbs[half] > floor[quadrants[half]]) {
					outline = Shapes.or(outline, ClimbShape(direction, half, floor[quadrants[half]], climbs[half]));
				}
			}
		}

		return outline;
	}

	/** Returns one half of a vertical strip of dust at the border. */
	private static VoxelShape ClimbShape(Direction direction, int half, int bottom, int top) {
		double start = half == 0 ? DUST_START : BLOCK / 2.0;
		double end = half == 0 ? BLOCK / 2.0 : DUST_END;
		return switch (direction) {
			case NORTH -> Block.box(start, bottom, 0.0, end, top, 1.0);
			case SOUTH -> Block.box(start, bottom, BLOCK - 1.0, end, top, BLOCK);
			case WEST -> Block.box(0.0, bottom, start, 1.0, top, end);
			default -> Block.box(BLOCK - 1.0, bottom, start, BLOCK, top, end);
		};
	}

	/** Returns the height of dust or of a repeater in the next block space, or NOTHING. */
	private static int HeightBeside(Level level, BlockPos next, int quadrant) {
		if (IsDust(level, next)) {
			return Floor(level, next)[quadrant];
		}

		return PartStorage.MainBlock(level, next).getBlock() instanceof DiodeBlock ? HeightOf(level, next) : NOTHING;
	}

	/** Whether there is redstone dust. */
	private static boolean IsDust(Level level, BlockPos pos) {
		return PartStorage.MainBlock(level, pos).is(Blocks.REDSTONE_WIRE);
	}

	/** Returns the height of the main block above its normal position in sixteenths of a block. */
	private static int HeightOf(Level level, BlockPos pos) {
		return PartStorage.Cell(level, pos).MainShift().getY();
	}
}
