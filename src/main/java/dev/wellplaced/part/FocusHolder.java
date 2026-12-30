package dev.wellplaced.part;

import java.util.Set;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/** Implemented by levels. */
public interface FocusHolder {
	@Nullable PartFocus wellplaced$focus();

	void wellplaced$setFocus(@Nullable PartFocus focus);

	@Nullable Seat wellplaced$seat();

	void wellplaced$setSeat(@Nullable Seat seat);

	/** Returns the positions whose parts wait to take over the main block, or null if nothing is postponed. */
	@Nullable Set<BlockPos> wellplaced$postponed();

	void wellplaced$setPostponed(@Nullable Set<BlockPos> positions);

	/** Whether the level itself changes a block. Some mods write into the chunk without asking the level. */
	boolean wellplaced$isChanging();
}
