package dev.wellplaced.part;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Calculates how high minecarts and rails are when some of the rails lie on slabs. */
public final class RailHeights {
	private static final double MIDDLE = 0.5;
	/** Carts on a lowered rail are in the block space below it, but not lower than this. */
	private static final double LOWEST_CART = 0.4;

	private RailHeights() {
	}

	/** Returns the lowered rail that carries a cart in the block space below it, or null. */
	public static @Nullable BlockPos RailAbove(Level level, double x, double y, double z) {
		BlockPos pos = BlockPos.containing(x, y, z);
		boolean canBeLowered = y - pos.getY() >= LOWEST_CART && !PartStorage.Map(level, pos).IsEmpty();
		if (!canBeLowered || IsRail(level, pos) || IsRail(level, pos.below())) {
			return null;
		}

		return IsLowered(level, pos.above()) ? pos.above() : null;
	}

	/** Whether there is a rail that lies on a slab. */
	public static boolean IsLowered(Level level, BlockPos pos) {
		return IsRail(level, pos) && HeightOf(level, pos) < 0.0;
	}

	/** Returns how far the rail at the location differs from a normal rail. Between two heights it is a ramp. */
	public static double Correction(Level level, BlockPos rail, BlockState state, double x, double z) {
		RailShape shape = ShapeOf(state);
		double own = HeightOf(level, rail);
		Direction ascending = Ascending(shape);
		boolean isStraight = ascending != null || shape == RailShape.EAST_WEST || shape == RailShape.NORTH_SOUTH;
		if (!isStraight) {
			return own;
		}

		Direction end = ascending != null ? ascending : shape == RailShape.EAST_WEST ? Direction.EAST : Direction.SOUTH;
		double far = ascending == null ? LevelEnd(level, rail, end, own) : UpperEnd(level, rail, end, own);
		double near = LevelEnd(level, rail, end.getOpposite(), own);
		if (ascending == null && far > own && near > own) {
			return own;
		}

		Vec3 distance = new Vec3(x, 0.0, z).subtract(rail.getX() + MIDDLE, 0.0, rail.getZ() + MIDDLE);
		return Mth.clampedLerp(distance.dot(end.getUnitVec3()) + MIDDLE, near, far);
	}

	/** Whether the rail is a ramp between two different heights. */
	public static boolean IsRamp(Level level, BlockPos rail, BlockState state) {
		double middleX = rail.getX() + MIDDLE;
		double middleZ = rail.getZ() + MIDDLE;
		double own = HeightOf(level, rail);
		return Correction(level, rail, state, middleX - MIDDLE, middleZ - MIDDLE) != own || Correction(level, rail, state, middleX + MIDDLE, middleZ + MIDDLE) != own;
	}

	/** The lower one of two rails reaches up to the higher one. */
	private static double LevelEnd(Level level, BlockPos rail, Direction end, double own) {
		BlockPos next = rail.relative(end);
		return IsRail(level, next) ? Math.max(own, HeightOf(level, next)) : own;
	}

	/** Returns the height of the rail that the upper end leads to, or the own height if there is none. */
	private static double UpperEnd(Level level, BlockPos rail, Direction end, double own) {
		BlockPos next = rail.relative(end).above();
		return IsRail(level, next) ? HeightOf(level, next) : own;
	}

	/** Returns the height of a rail above its normal position. */
	private static double HeightOf(Level level, BlockPos rail) {
		Part place = PartStorage.PlacedMain(level, rail, PartStorage.MainBlock(level, rail));
		return place == null ? 0.0 : place.Offset().y;
	}

	/** Whether there is a rail. */
	private static boolean IsRail(Level level, BlockPos pos) {
		return BaseRailBlock.isRail(PartStorage.MainBlock(level, pos));
	}

	/** Returns the shape of a rail. */
	private static RailShape ShapeOf(BlockState state) {
		return state.getValue(((BaseRailBlock) state.getBlock()).getShapeProperty());
	}

	/** Returns the direction in which the rail climbs, or null. */
	private static @Nullable Direction Ascending(RailShape shape) {
		return switch (shape) {
			case ASCENDING_EAST -> Direction.EAST;
			case ASCENDING_WEST -> Direction.WEST;
			case ASCENDING_NORTH -> Direction.NORTH;
			case ASCENDING_SOUTH -> Direction.SOUTH;
			default -> null;
		};
	}
}
