package dev.wellplaced.part;

import com.mojang.serialization.Codec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * The attached value of a chunk. It is changed in place, so Fabric only sends all parts together with the chunk itself. Later changes
 * are sent one block space at a time.
 */
public final class ChunkParts {
	public static final Codec<ChunkParts> CODEC = PartMap.CODEC.xmap(ChunkParts::new, ChunkParts::Map);
	public static final StreamCodec<RegistryFriendlyByteBuf, ChunkParts> STREAM_CODEC = PartMap.STREAM_CODEC.map(ChunkParts::new, ChunkParts::Map);

	private volatile PartMap m_map;

	/** Creates the data of a chunk. */
	public ChunkParts(PartMap map) {
		this.m_map = map;
	}

	/** Returns the current data. */
	public PartMap Map() {
		return this.m_map;
	}

	/** Replaces the data. */
	void Set(PartMap newMap) {
		this.m_map = newMap;
	}
}
