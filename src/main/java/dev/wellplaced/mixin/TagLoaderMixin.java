package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.wellplaced.slab.SlabTags;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagLoader;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

/** Gives upright slabs all block tags of the original ones. */
@Mixin(TagLoader.class)
abstract class TagLoaderMixin {
	@ModifyReturnValue(method = "build", at = @At("RETURN"))
	private Map<Identifier, List<Object>> wellplaced$tagUprightSlabs(Map<Identifier, List<Object>> tags) {
		tags.replaceAll((id, elements) -> SlabTags.WithForms(elements));
		return tags;
	}
}
