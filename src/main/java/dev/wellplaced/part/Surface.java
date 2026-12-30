package dev.wellplaced.part;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.Vec3;

/**
 * A surface that carries parts. It points from the parts to their support, so DOWN is a floor and UP is a ceiling. Layer 0 lies at the
 * border of the block space, and layer 1 lies in its middle, for example on the step of a stair. A surface has four quadrants. Within a
 * quadrant index, bit 0 is the positive half of the u axis and bit 1 the positive half of the v axis.
 */
public record Surface(Direction support, int layer) {
	public static final int QUADRANTS = 4;
	public static final int LAYERS = 2;
	/** The mask of all quadrants. */
	public static final int ALL_QUADRANTS = 15;

	/** Returns the surface whose given face contains the point. The point must lie slightly in front of the face. */
	public static Surface At(Direction face, Vec3 point) {
		Direction support = face.getOpposite();
		int half = point.get(face.getAxis()) < 0.5 ? 0 : 1;
		return new Surface(support, IsNegative(support) ? half : 1 - half);
	}

	/** Returns the surface that the part uses. */
	public static Surface Of(Part part) {
		Surface border = new Surface(part.support(), 0);
		return part.octants() == 0 || border.QuadrantsOf(part.octants()) != 0 ? border : new Surface(part.support(), 1);
	}

	/** Returns the first axis along the surface. */
	public Direction.Axis UAxis() {
		return this.support.getAxis() == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
	}

	/** Returns the second axis along the surface. */
	public Direction.Axis VAxis() {
		return this.support.getAxis() == Direction.Axis.Y ? Direction.Axis.Z : Direction.Axis.Y;
	}

	/** Returns the octant of a quadrant in the given layer. */
	public int Octant(int quadrant, int layer) {
		int octant = (quadrant & 1) == 0 ? 0 : Octants.Bit(this.UAxis());
		octant |= (quadrant & 2) == 0 ? 0 : Octants.Bit(this.VAxis());
		boolean isPositiveHalf = IsNegative(this.support) == (layer == 1);
		return isPositiveHalf ? octant | Octants.Bit(this.support.getAxis()) : octant;
	}

	/** Returns the octants that a part with the given depth covers in the given quadrants. */
	public int Octants(int quadrants, int depth) {
		int octants = 0;
		for (int quadrant = 0; quadrant < QUADRANTS; quadrant++) {
			if ((quadrants & 1 << quadrant) != 0) {
				for (int covered = this.layer; covered < Math.min(this.layer + depth, LAYERS); covered++) {
					octants |= 1 << this.Octant(quadrant, covered);
				}
			}
		}

		return octants;
	}

	/** Returns the quadrants whose octants directly at this surface are part of the mask. */
	public int QuadrantsOf(int octants) {
		int quadrants = 0;
		for (int quadrant = 0; quadrant < QUADRANTS; quadrant++) {
			if ((octants & 1 << this.Octant(quadrant, this.layer)) != 0) {
				quadrants |= 1 << quadrant;
			}
		}

		return quadrants;
	}

	/** Returns the quadrants that the neighbor block behind the surface covers. It may end up to two sixteenths before the border. */
	public int CoveredBy(VoxelShape behind) {
		int quadrants = 0;
		for (int quadrant = 0; quadrant < QUADRANTS; quadrant++) {
			AABB octant = Octants.Box(this.Octant(quadrant, 1));
			double start = IsNegative(this.support) ? 13.0 / 16.0 : 2.0 / 16.0;
			double end = start + 1.0 / 16.0;
			AABB probe = switch (this.support.getAxis()) {
				case X -> new AABB(start, octant.minY, octant.minZ, end, octant.maxY, octant.maxZ);
				case Y -> new AABB(octant.minX, start, octant.minZ, octant.maxX, end, octant.maxZ);
				case Z -> new AABB(octant.minX, octant.minY, start, octant.maxX, octant.maxY, end);
			};
			if (!Shapes.joinIsNotEmpty(behind, Shapes.create(probe), BooleanOp.ONLY_SECOND)) {
				quadrants |= 1 << quadrant;
			}
		}

		return quadrants;
	}

	/** Whether the direction points to lower coordinates. */
	private static boolean IsNegative(Direction direction) {
		return direction.getAxisDirection() == Direction.AxisDirection.NEGATIVE;
	}
}
