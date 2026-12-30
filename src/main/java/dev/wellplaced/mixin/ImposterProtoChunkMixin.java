package dev.wellplaced.mixin;

import dev.wellplaced.part.PartHolder;
import dev.wellplaced.part.PartMap;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Forwards to the real chunk. */
@Mixin(ImposterProtoChunk.class)
abstract class ImposterProtoChunkMixin implements PartHolder {
	@Shadow
	@Final
	private LevelChunk wrapped;

	@Override
	public PartMap wellplaced$parts() {
		return ((PartHolder) this.wrapped).wellplaced$parts();
	}
}
