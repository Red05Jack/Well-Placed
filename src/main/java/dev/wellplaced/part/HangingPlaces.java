package dev.wellplaced.part;

import dev.wellplaced.rules.Feature;
import dev.wellplaced.rules.Rules;
import dev.wellplaced.slab.VerticalSlabBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Calculates how far entities that hang on blocks have to move to touch blocks that are not at their normal place. */
public final class HangingPlaces {
	private HangingPlaces() {
	}

	/**
	 * @param pos the block space of the entity
	 * @param facing the direction in which the entity looks
	 */
	public static Vec3 OffsetOn(Level level, BlockPos pos, Direction facing) {
		BlockPos supportPos = pos.relative(facing.getOpposite());
		Vec3 offset = OffsetOf(level, supportPos);
		BlockState support = PartStorage.MainBlock(level, supportPos);
		if (support.getBlock() instanceof VerticalSlabBlock) {
			boolean isOpenSide = support.getValue(VerticalSlabBlock.FACING) == facing.getOpposite() && !PartSlots.IsFull(level, supportPos);
			return isOpenSide ? offset.add(facing.getUnitVec3().scale(-0.5)) : offset;
		}

		boolean isPlain = offset.equals(Vec3.ZERO) && PartSlots.IsHalf(support);
		if (!isPlain || !Rules.Of(level).IsEnabled(Feature.SLAB_SEATING)) {
			return offset;
		}

		int filled = Octants.Filled(Spaces.Solid(level, supportPos));
		boolean isNearFree = new Surface(facing.getOpposite(), 1).QuadrantsOf(filled) != Surface.ALL_QUADRANTS;
		boolean isNearHalfOpen = isNearFree && new Surface(facing, 0).QuadrantsOf(filled) == 0;
		return isNearHalfOpen ? facing.getUnitVec3().scale(-0.5) : offset;
	}

	/** Returns how far the main block is away from its normal place. A block that a piston moves already has its data. */
	public static Vec3 OffsetOf(Level level, BlockPos pos) {
		PartCell cell = PartStorage.Cell(level, pos);
		BlockState main = PartStorage.MainBlock(level, pos);
		Part place = main.is(Blocks.MOVING_PISTON) ? cell.Main() : cell.IsEmpty() ? null : PartStorage.PlacedMain(level, pos, main);
		return place == null ? Vec3.ZERO : place.Offset();
	}
}
