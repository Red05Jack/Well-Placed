package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.wellplaced.part.HangingPlaces;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

/** Puts item frames directly on blocks that are not at their normal place. */
@Mixin(ItemFrame.class)
abstract class ItemFrameMixin {
	@ModifyReturnValue(method = "createBoundingBox", at = @At("RETURN"))
	private AABB wellplaced$touchSupport(AABB original, BlockPos pos, Direction direction, boolean hasFramedMap) {
		return original.move(HangingPlaces.OffsetOn(((ItemFrame) (Object) this).level(), pos, direction));
	}
}
