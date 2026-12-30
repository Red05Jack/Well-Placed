package dev.wellplaced.part;

import dev.wellplaced.slab.VerticalSlabBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/** Shows the light engine which halves of a block space are really closed. Used on light threads. */
public final class LightView {
	private static final int LOWER = 0b00001111;
	private static final int UPPER = 0b11110000;

	private LightView() {
	}

	/** Returns a state that blocks as much light as everything in the block space. */
	public static BlockState StateAt(PartMap map, BlockPos pos, BlockState original) {
		if (map.IsEmpty()) {
			return original;
		}

		PartCell cell = map.Get(pos.asLong());
		int shift = OpaqueShift(cell);
		int own = shift == 0 ? OctantsOf(original) : shift < 0 ? LOWER : UPPER;
		int others = OpaqueShift(map.Get(pos.above().asLong())) < 0 ? UPPER : 0;
		others |= OpaqueShift(map.Get(pos.below().asLong())) > 0 ? LOWER : 0;
		for (Part part : cell.Parts()) {
			others |= OctantsOf(part.state());
		}

		if (shift == 0 && (others & ~own) == 0) {
			return original;
		}

		return switch (own | others) {
			case Octants.ALL -> Blocks.STONE.defaultBlockState();
			case LOWER -> Blocks.STONE_SLAB.defaultBlockState();
			case UPPER -> Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
			default -> original;
		};
	}

	/** Whether the change opens or closes a half for light. */
	public static boolean HasChanged(PartCell oldCell, PartCell newCell) {
		return OpaqueShift(oldCell) != OpaqueShift(newCell) || ClosedByParts(oldCell) != ClosedByParts(newCell);
	}

	/** Returns the octants that upright and lying slabs among the parts fill. */
	private static int ClosedByParts(PartCell cell) {
		return cell.Parts().stream().mapToInt(part -> OctantsOf(part.state())).reduce(0, (first, second) -> first | second);
	}

	/** Returns how far an opaque main block is moved up or down by half a block, or 0. */
	private static int OpaqueShift(PartCell cell) {
		Part main = cell.Main();
		return main != null && main.state().isSolidRender() && Math.abs(main.shift().getY()) == Seat.HALF ? main.shift().getY() : 0;
	}

	/** Returns the octants that a slab fills. */
	private static int OctantsOf(BlockState state) {
		if (state.isSolidRender()) {
			return Octants.ALL;
		}

		if (!PartSlots.IsHalf(state) || !state.canOcclude()) {
			return 0;
		}

		if (state.getBlock() instanceof VerticalSlabBlock) {
			return new Surface(state.getValue(VerticalSlabBlock.FACING), 0).Octants(Surface.ALL_QUADRANTS, 1);
		}

		return state.getValue(SlabBlock.TYPE) == SlabType.TOP ? UPPER : LOWER;
	}
}
