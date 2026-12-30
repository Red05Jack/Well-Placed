package dev.wellplaced.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.wellplaced.slab.VerticalSlabs;
import java.util.List;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;

/** Colors upright slabs like the original ones. */
@Mixin(BlockColors.class)
abstract class BlockColorsMixin {
	@WrapMethod(method = "getTintSources")
	private List<BlockTintSource> wellplaced$useSlab(BlockState state, Operation<List<BlockTintSource>> original) {
		return original.call(VerticalSlabs.Lying(state));
	}
}
