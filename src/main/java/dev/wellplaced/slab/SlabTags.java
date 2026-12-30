package dev.wellplaced.slab;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;

/** Adds the upright slabs to block tags. */
public final class SlabTags {
	private SlabTags() {
	}

	/** Returns the elements of a tag together with the upright forms of its slabs. Tags of other registries stay the same. */
	public static List<Object> WithForms(List<Object> elements) {
		List<Object> forms = new ArrayList<>();
		for (Object element : elements) {
			VerticalSlabBlock form = element instanceof Holder<?> holder && holder.isBound() && holder.value() instanceof Block block
				? VerticalSlabs.FormOf(block)
				: null;
			if (form != null) {
				forms.add(BuiltInRegistries.BLOCK.wrapAsHolder(form));
			}
		}

		if (forms.isEmpty()) {
			return elements;
		}

		forms.addAll(0, elements);
		return List.copyOf(forms);
	}
}
