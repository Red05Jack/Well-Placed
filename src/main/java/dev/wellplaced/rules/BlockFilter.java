package dev.wellplaced.rules;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.state.BlockState;

/** The blocks that the mod leaves alone. An entry is a block id, a whole mod such as "mod:*", or a tag such as "#mod:tag". */
public record BlockFilter(List<String> entries) {
	public static final BlockFilter EMPTY = new BlockFilter(List.of());

	private static final String TAG_PREFIX = "#";
	private static final String WHOLE_MOD_SUFFIX = ":*";

	public BlockFilter {
		entries = List.copyOf(entries);
	}

	/** Returns the first entry that is not written correctly. Blocks that do not exist are fine, because their mod may be missing. */
	public Optional<String> FindInvalidEntry() {
		return this.entries.stream().filter(entry -> !IsValid(entry)).findFirst();
	}

	/** Whether an entry names the block, its mod, or one of its tags. */
	public boolean Matches(BlockState state) {
		if (this.entries.isEmpty()) {
			return false;
		}

		Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
		return this.entries.stream().anyMatch(entry -> Matches(entry, id, state));
	}

	/** Whether the entry names the block, its mod, or one of its tags. */
	private static boolean Matches(String entry, Identifier id, BlockState state) {
		if (entry.startsWith(TAG_PREFIX)) {
			return state.is(TagKey.create(Registries.BLOCK, Identifier.parse(entry.substring(TAG_PREFIX.length()))));
		}

		return entry.endsWith(WHOLE_MOD_SUFFIX)
			? entry.equals(id.getNamespace() + WHOLE_MOD_SUFFIX)
			: Identifier.parse(entry).equals(id);
	}

	/** Whether the entry is written correctly. */
	private static boolean IsValid(String entry) {
		if (entry.startsWith(TAG_PREFIX)) {
			return Identifier.tryParse(entry.substring(TAG_PREFIX.length())) != null;
		}

		return entry.endsWith(WHOLE_MOD_SUFFIX)
			? Identifier.isValidNamespace(entry.substring(0, entry.length() - WHOLE_MOD_SUFFIX.length()))
			: Identifier.tryParse(entry) != null;
	}
}
