package dev.wellplaced.part;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Measures what really is in a block space, including blocks that reach in from above or below. */
public final class Spaces {
	private static final double TOLERANCE = 1.0E-6;

	private Spaces() {
	}

	/** Returns the shape of the main block at its place. Blocks that disappear when something is placed do not count. */
	public static VoxelShape Main(Level level, BlockPos pos) {
		BlockState main = PartStorage.MainBlock(level, pos);
		return PartSlots.IsOpen(main) ? Shapes.empty() : main.getShape(level, pos);
	}

	/** Returns everything in the block space. */
	public static VoxelShape Solid(Level level, BlockPos pos) {
		VoxelShape main = Main(level, pos);
		if (PartStorage.Map(level, pos).IsEmpty()) {
			return main;
		}

		return Shapes.or(main, PartStorage.Cell(level, pos).Outline(), Protruding(level, pos, false));
	}

	/** Returns the hitboxes or the collision of the blocks above and below that reach into this block space. */
	public static VoxelShape Protruding(Level level, BlockPos pos, boolean isCollision) {
		return Shapes.or(ProtrudingFrom(level, pos, Direction.UP, isCollision), ProtrudingFrom(level, pos, Direction.DOWN, isCollision));
	}

	/** Whether nothing in the block space differs from the normal game. */
	public static boolean IsPlain(Level level, BlockPos pos) {
		return PartStorage.Cell(level, pos).IsEmpty() && Protruding(level, pos, false).isEmpty();
	}

	/** Lets a ray also hit the blocks that reach out of their block space into one that the ray crosses. */
	public static BlockHitResult Clip(Level level, ClipContext context, BlockHitResult original) {
		BlockHitResult protruding = BlockGetter.traverseBlocks(
			context.getFrom(), context.getTo(), context, (current, pos) -> ClipNeighbors(level, current, pos), current -> null
		);
		if (protruding == null) {
			return original;
		}

		Vec3 from = context.getFrom();
		boolean isNearer = original.getType() == HitResult.Type.MISS
			|| from.distanceToSqr(protruding.getLocation()) < from.distanceToSqr(original.getLocation());
		return isNearer ? protruding : original;
	}

	/** Returns the hit on a block that reaches into this space from above or below, or null. */
	private static @Nullable BlockHitResult ClipNeighbors(Level level, ClipContext context, BlockPos pos) {
		if (PartStorage.Map(level, pos).IsEmpty()) {
			return null;
		}

		BlockHitResult nearest = null;
		for (Direction direction : new Direction[] {Direction.UP, Direction.DOWN}) {
			BlockPos neighbor = pos.relative(direction);
			if (PartStorage.Cell(level, neighbor).IsEmpty()) {
				continue;
			}

			VoxelShape shape = context.getBlockShape(PartStorage.MainBlock(level, neighbor), level, neighbor);
			BlockHitResult hit = shape.clip(context.getFrom(), context.getTo(), neighbor);
			boolean isNearer = hit != null
				&& (nearest == null || context.getFrom().distanceToSqr(hit.getLocation()) < context.getFrom().distanceToSqr(nearest.getLocation()));
			nearest = isNearer ? hit : nearest;
		}

		return nearest;
	}

	/** Returns what the block in the given direction puts into this block space. */
	static VoxelShape ProtrudingFrom(Level level, BlockPos pos, Direction direction, boolean isCollision) {
		BlockPos neighbor = pos.relative(direction);
		PartCell cell = PartStorage.Cell(level, neighbor);
		if (cell.IsEmpty()) {
			return Shapes.empty();
		}

		VoxelShape parts = isCollision ? cell.Collision() : cell.Outline();
		BlockState state = PartStorage.MainBlock(level, neighbor);
		Part main = PartStorage.PlacedMain(level, neighbor, state);
		VoxelShape shape = main == null ? parts : Shapes.or(parts, isCollision ? main.Collision() : main.Outline());
		if (shape.isEmpty()) {
			return shape;
		}

		boolean reachesOut = direction == Direction.UP ? shape.min(Direction.Axis.Y) < -TOLERANCE : shape.max(Direction.Axis.Y) > 1.0 + TOLERANCE;
		return reachesOut ? shape.move(direction.getUnitVec3()) : Shapes.empty();
	}
}
