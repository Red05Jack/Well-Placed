package dev.wellplaced.part;

import net.minecraft.core.BlockPos;

/** Implemented by chunks. */
public interface PartHolder {
	/** Safe to call from any thread. */
	PartMap wellplaced$parts();

	/** Shows a changed cell to the light engine and the renderer. Only loaded chunks support this. */
	default void wellplaced$showCell(BlockPos pos, PartCell cell) {
		throw new UnsupportedOperationException("Only loaded chunks can change parts");
	}
}
