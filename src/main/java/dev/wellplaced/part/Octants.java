package dev.wellplaced.part;

import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Bit masks of the eight octants of a block space. Within an octant index, bit 0 is east, bit 1 is south, and bit 2 is up. */
public final class Octants {
	public static final int COUNT = 8;
	public static final int ALL = (1 << COUNT) - 1;

	private Octants() {
	}

	/** The octants that the shape reaches into. */
	public static int Touched(VoxelShape shape) {
		int mask = 0;
		for (int octant = 0; octant < COUNT; octant++) {
			if (Shapes.joinIsNotEmpty(shape, Shapes.create(Box(octant)), BooleanOp.AND)) {
				mask |= 1 << octant;
			}
		}

		return mask;
	}

	/** The octants that the shape fills completely. */
	public static int Filled(VoxelShape shape) {
		int mask = 0;
		for (int octant = 0; octant < COUNT; octant++) {
			if (!Shapes.joinIsNotEmpty(shape, Shapes.create(Box(octant)), BooleanOp.ONLY_SECOND)) {
				mask |= 1 << octant;
			}
		}

		return mask;
	}

	/** Returns the space of an octant. */
	public static AABB Box(int octant) {
		double x = (octant & Bit(Direction.Axis.X)) == 0 ? 0.0 : 0.5;
		double y = (octant & Bit(Direction.Axis.Y)) == 0 ? 0.0 : 0.5;
		double z = (octant & Bit(Direction.Axis.Z)) == 0 ? 0.0 : 0.5;
		return new AABB(x, y, z, x + 0.5, y + 0.5, z + 0.5);
	}

	/** Returns the direction from the middle of the block space to the octant, which is -1 or 1 along each axis. */
	public static Vec3i Corner(int octant) {
		return new Vec3i(
			(octant & Bit(Direction.Axis.X)) == 0 ? -1 : 1, (octant & Bit(Direction.Axis.Y)) == 0 ? -1 : 1, (octant & Bit(Direction.Axis.Z)) == 0 ? -1 : 1
		);
	}

	/** Returns the octant in the direction from the middle of the block space. */
	public static int At(Vec3i corner) {
		return (corner.getX() > 0 ? Bit(Direction.Axis.X) : 0) | (corner.getY() > 0 ? Bit(Direction.Axis.Y) : 0) | (corner.getZ() > 0 ? Bit(Direction.Axis.Z) : 0);
	}

	/** Returns the bit that tells the two halves along the axis apart. */
	static int Bit(Direction.Axis axis) {
		return switch (axis) {
			case X -> 1;
			case Z -> 2;
			case Y -> 4;
		};
	}
}
