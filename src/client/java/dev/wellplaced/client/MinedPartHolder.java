package dev.wellplaced.client;

import net.minecraft.core.BlockPos;

/** Implemented by the game mode of the client. */
public interface MinedPartHolder {
	/** Returns the slot of the part that the player mines at the position, or NONE. */
	int wellplaced$minedSlot(BlockPos pos);
}
