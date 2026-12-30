package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.wellplaced.part.HangingPlaces;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

/** A moved painting still belongs to the block spaces behind its normal place. */
@Mixin(HangingEntity.class)
abstract class HangingEntityMixin {
	@ModifyReturnValue(method = "calculateSupportBox", at = @At("RETURN"))
	private AABB wellplaced$findSupport(AABB original) {
		HangingEntity entity = (HangingEntity) (Object) this;
		return original.move(HangingPlaces.OffsetOn(entity.level(), entity.getPos(), entity.getDirection()).scale(-1.0));
	}
}
