package dev.wellplaced.part;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The place where a new part should go.
 *
 * @param click the clicked location within the block space
 * @param blocked the octants that the main block reaches into
 * @param carrying the quadrants of the surface that can carry parts
 * @param stack the place of the small block that carries the new part, or null if the surface belongs to another block
 * @param side the side of a fence that was clicked to place another one next to it, or null
 */
public record PlaceTarget(BlockPos pos, Surface surface, Vec3 click, int blocked, int carrying, @Nullable Stack stack, @Nullable Direction side) {
	/**
	 * @param main the shape of the main block
	 * @param behind the shape of the neighbor block in the direction of the support
	 */
	public static PlaceTarget Of(BlockPos pos, Surface surface, Vec3 click, VoxelShape main, VoxelShape behind) {
		int carrying = surface.layer() == 0
			? surface.CoveredBy(behind)
			: new Surface(surface.support(), 0).QuadrantsOf(Octants.Filled(main));
		return new PlaceTarget(pos, surface, click, Octants.Touched(main), carrying, null, null);
	}

	/** Returns a copy in which more octants are in use. */
	public PlaceTarget WithBlocked(int octants) {
		return new PlaceTarget(this.pos, this.surface, this.click, this.blocked | octants, this.carrying, this.stack, this.side);
	}

	/**
	 * Returns the target that takes over the exact place of the carrying block. On a slab, the carrying block ends in the middle of the next
	 * block space, so the new one starts there.
	 */
	public static PlaceTarget On(BlockPos pos, Direction support, Vec3 click, VoxelShape main, Part carrier) {
		int quadrants = new Surface(support, 1).QuadrantsOf(carrier.octants());
		int distance = carrier.shift().get(support.getAxis()) * -support.getAxisDirection().getStep();
		return new PlaceTarget(pos, new Surface(support, distance == Seat.HALF ? 1 : 0), click, Octants.Touched(main), 0, new Stack(quadrants, carrier.shift()), null);
	}

	/**
	 * The place of the carrying block.
	 *
	 * @param quadrants the quadrants of the carrying block, or 0 if it stands in the middle
	 * @param shift the shift of the carrying block
	 */
	public record Stack(int quadrants, Vec3i shift) {
	}
}
