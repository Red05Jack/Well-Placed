package dev.wellplaced.mixin;

import dev.wellplaced.part.ChunkParts;
import dev.wellplaced.part.PartHolder;
import dev.wellplaced.part.PartMap;
import dev.wellplaced.part.PartStorage;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;

/** Lets the light engine read the parts of chunks that are still being loaded. */
@Mixin(ChunkAccess.class)
abstract class ChunkAccessMixin implements PartHolder {
	@Override
	public PartMap wellplaced$parts() {
		ChunkParts attached = ((ChunkAccess) (Object) this).getAttached(PartStorage.TYPE);
		return attached == null ? PartMap.EMPTY : attached.Map();
	}
}
