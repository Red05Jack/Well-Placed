package dev.wellplaced.rules;

import java.util.Locale;

/** The features that a server can switch off. The name is used in the settings file and for the game rule. */
public enum Feature {
	SMALL_BLOCKS,
	FENCE_ROWS,
	SLAB_SEATING,
	STAIR_SEATING,
	SLAB_STACKING,
	MIXED_SLABS,
	VERTICAL_SLABS,
	HALF_STEP_REDSTONE,
	WATER_ABOVE_SLABS;

	/** Returns the name in the settings file and of the game rule. */
	public String Key() {
		return this.name().toLowerCase(Locale.ROOT);
	}
}
