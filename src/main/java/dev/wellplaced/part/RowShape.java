package dev.wellplaced.part;

import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.Vec3;

/**
 * The geometry of fences, walls, panes, and gates that are not in the middle of their block space. The post moves, and the arms become
 * longer or shorter, so they still end at the border. Shapes and pictures use the same calculation.
 */
public final class RowShape {
	/** The distance of a moved fence from the middle in sixteenths of a block. */
	public static final int SHIFT = 4;
	private static final int BLOCK = 16;
	private static final int OCTANT_COUNT = 8;
	private static final int NEGATIVE_HALF = 1;
	private static final int POSITIVE_HALF = 2;
	private static final int BOTH_HALVES = NEGATIVE_HALF | POSITIVE_HALF;
	private static final double MIDDLE = 0.5;
	private static final double TOLERANCE = 1.0E-6;
	private static final Map<Key, VoxelShape> SHAPES = new ConcurrentHashMap<>();

	private RowShape() {
	}

	/** Returns the bit of a horizontal direction in a mask. */
	public static int Bit(Direction direction) {
		return 1 << direction.get2DDataValue();
	}

	/** Returns the horizontal axis across a horizontal direction. */
	public static Direction.Axis Across(Direction direction) {
		return direction.getAxis() == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
	}

	/** Whether the block is away from the middle in a horizontal direction. */
	public static boolean IsMoved(Vec3i shift) {
		return shift.getX() != 0 || shift.getZ() != 0;
	}

	/** Whether a fence with this shift is in the middle of one half of the block space. */
	static boolean IsInHalf(Vec3i shift) {
		return Math.abs(shift.getX()) + Math.abs(shift.getZ()) == SHIFT && (shift.getX() == 0 || shift.getZ() == 0);
	}

	/** Whether the fence has an arm in the horizontal direction. A gate reaches to both sides. */
	public static boolean IsConnected(BlockState state, Direction direction) {
		if (state.getBlock() instanceof FenceGateBlock) {
			return state.getValue(FenceGateBlock.FACING).getAxis() != direction.getAxis();
		}

		return state.getBlock() instanceof WallBlock
			? state.getValue(WallBlock.PROPERTY_BY_DIRECTION.get(direction)) != WallSide.NONE
			: state.getValue(CrossCollisionBlock.PROPERTY_BY_DIRECTION.get(direction));
	}

	/** Returns all octants that the fence needs. */
	public static int Octants(BlockState state, Vec3i shift) {
		int octants = state.getBlock() instanceof FenceGateBlock ? 0 : PostOctants(shift);
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			octants |= IsConnected(state, direction) ? ArmOctants(shift, direction) : 0;
		}

		return octants;
	}

	/** Returns the octants that a post needs. */
	public static int PostOctants(Vec3i shift) {
		return Columns(Halves(shift.getX()), Halves(shift.getZ()));
	}

	/** Returns the octants that an arm needs, including the post. */
	public static int ArmOctants(Vec3i shift, Direction direction) {
		int side = direction.getAxisDirection() == Direction.AxisDirection.POSITIVE ? POSITIVE_HALF : NEGATIVE_HALF;
		boolean isAlongX = direction.getAxis() == Direction.Axis.X;
		return Columns(Halves(shift.getX()) | (isAlongX ? side : 0), Halves(shift.getZ()) | (isAlongX ? 0 : side));
	}

	/** Returns the lowest octant of the post, which never changes. */
	static int PostOctant(Vec3i shift) {
		return Integer.numberOfTrailingZeros(PostOctants(shift));
	}

	/** Returns the hitbox of the fence at its place. */
	static VoxelShape Outline(Part row) {
		return ShapeOf(row, false);
	}

	/** Returns the collision of the fence at its place. */
	static VoxelShape Collision(Part row) {
		return ShapeOf(row, true);
	}

	/**
	 * Returns the new coordinate of a point of the model. Points in the post move with it, and points at the border stay.
	 *
	 * @param coordinate the coordinate between 0 and 1
	 */
	public static double Map(Part row, Direction.Axis axis, double coordinate) {
		double shift = (double) row.shift().get(axis) / BLOCK;
		double start = MIDDLE - PostRadius(row.state().getBlock());
		if (row.state().getBlock() instanceof FenceGateBlock || coordinate >= start - TOLERANCE && coordinate <= 1.0 - start + TOLERANCE) {
			return coordinate + shift;
		}

		double borderDistance = coordinate < MIDDLE ? coordinate : 1.0 - coordinate;
		return coordinate + shift * borderDistance / start;
	}

	/** Returns the piece at the border that leads to a neighbor in the middle. */
	public static Bend BendAt(Part row, Direction direction) {
		Direction.Axis across = Across(direction);
		boolean isPositive = row.shift().get(across) > 0;
		Direction arm = isPositive ? across.getNegative() : across.getPositive();
		double radius = ArmRadius(row.state().getBlock());
		double length = (double) SHIFT / BLOCK + radius;
		Vec3 move = direction.getUnitVec3().add(arm.getOpposite().getUnitVec3()).scale(MIDDLE - radius);
		return new Bend(OnlyArm(row.state(), direction, arm), across, isPositive ? length : 1.0 - length, isPositive, move);
	}

	/** Returns a state that only has the given arm, which is as high as the one in the other direction. */
	private static BlockState OnlyArm(BlockState state, Direction original, Direction arm) {
		BlockState result = state;
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			if (state.getBlock() instanceof WallBlock) {
				WallSide side = direction == arm ? state.getValue(WallBlock.PROPERTY_BY_DIRECTION.get(original)) : WallSide.NONE;
				result = result.setValue(WallBlock.PROPERTY_BY_DIRECTION.get(direction), side).setValue(WallBlock.UP, false);
			} else {
				result = result.setValue(CrossCollisionBlock.PROPERTY_BY_DIRECTION.get(direction), direction == arm);
			}
		}

		return result;
	}

	/** Returns the moved hitbox or collision. Shapes of moved fences are calculated only once. */
	private static VoxelShape ShapeOf(Part row, boolean isCollision) {
		VoxelShape original = isCollision ? SmallBlocks.Collision(row.state()) : SmallBlocks.Outline(row.state());
		return IsMoved(row.shift())
			? SHAPES.computeIfAbsent(new Key(row.state(), row.shift(), row.bends(), isCollision), key -> MoveShape(row, original, isCollision))
			: original.move(row.Offset());
	}

	/** Moves every box of the shape and adds the bends. */
	private static VoxelShape MoveShape(Part row, VoxelShape original, boolean isCollision) {
		double height = (double) row.shift().getY() / BLOCK;
		VoxelShape result = Shapes.empty();
		for (AABB box : original.toAabbs()) {
			AABB moved = new AABB(
				Map(row, Direction.Axis.X, box.minX), box.minY + height, Map(row, Direction.Axis.Z, box.minZ),
				Map(row, Direction.Axis.X, box.maxX), box.maxY + height, Map(row, Direction.Axis.Z, box.maxZ)
			);
			result = Shapes.or(result, Shapes.create(moved));
		}

		for (Direction direction : Direction.Plane.HORIZONTAL) {
			if ((row.bends() & Bit(direction)) != 0) {
				result = Shapes.or(result, BendAt(row, direction).ShapeOf(isCollision).move(0.0, height, 0.0));
			}
		}

		return result.optimize();
	}

	/** Returns the halves of the block space that a post with the shift reaches into. */
	private static int Halves(int shift) {
		return shift == 0 ? BOTH_HALVES : shift < 0 ? NEGATIVE_HALF : POSITIVE_HALF;
	}

	/** Returns the lower and upper octants of the given halves. */
	private static int Columns(int halvesX, int halvesZ) {
		int octants = 0;
		for (int octant = 0; octant < OCTANT_COUNT; octant++) {
			boolean isInX = (halvesX & 1 << (octant & 1)) != 0;
			boolean isInZ = (halvesZ & 1 << (octant >> 1 & 1)) != 0;
			octants |= isInX && isInZ ? 1 << octant : 0;
		}

		return octants;
	}

	/** Returns half the width of the post in blocks. */
	private static double PostRadius(Block block) {
		return (block instanceof WallBlock ? 4.0 : block instanceof IronBarsBlock ? 1.0 : 2.0) / BLOCK;
	}

	/** Returns half the width of an arm in blocks. */
	private static double ArmRadius(Block block) {
		return (block instanceof WallBlock ? 3.0 : 1.0) / BLOCK;
	}

	/** Identifies a shape. */
	private record Key(BlockState state, Vec3i shift, int bends, boolean isCollision) {
	}

	/**
	 * A piece of an arm along the border of the block space.
	 *
	 * @param state the state whose only arm has the right direction
	 * @param axis the axis of the arm
	 * @param limit the end of the piece on the axis
	 * @param keepsLower whether the piece is on the lower side of the limit
	 * @param move the distance to its place
	 */
	public record Bend(BlockState state, Direction.Axis axis, double limit, boolean keepsLower, Vec3 move) {
		/** Returns the hitbox or the collision of the piece. */
		private VoxelShape ShapeOf(boolean isCollision) {
			double min = this.keepsLower ? 0.0 : this.limit;
			double max = this.keepsLower ? this.limit : 1.0;
			VoxelShape kept = this.axis == Direction.Axis.X ? Shapes.box(min, 0.0, 0.0, max, 2.0, 1.0) : Shapes.box(0.0, 0.0, min, 1.0, 2.0, max);
			VoxelShape shape = isCollision ? SmallBlocks.Collision(this.state) : SmallBlocks.Outline(this.state);
			VoxelShape piece = Shapes.join(shape, kept, BooleanOp.AND).move(this.move);
			return Shapes.join(piece, Shapes.box(0.0, 0.0, 0.0, 1.0, 2.0, 1.0), BooleanOp.AND);
		}
	}
}
