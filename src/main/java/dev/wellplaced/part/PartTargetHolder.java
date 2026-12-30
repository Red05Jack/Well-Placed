package dev.wellplaced.part;

import net.minecraft.core.BlockPos;

/** Implemented by the server-side game mode. Remembers which part the client is mining. */
public interface PartTargetHolder {
	void wellplaced$setTarget(BlockPos pos, int slot);

	/** Returns the slot that the client named for the position, or NONE. */
	int wellplaced$targetSlot(BlockPos pos);
}
