package dev.wellplaced.mixin;

import dev.wellplaced.part.HangingPlaces;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Mixin;

/** Keeps the knot on a fence that is not at its normal place. */
@Mixin(LeashFenceKnotEntity.class)
abstract class LeashFenceKnotEntityMixin {
	@Inject(method = "recalculateBoundingBox", at = @At("TAIL"))
	private void wellplaced$followFence(CallbackInfo ci) {
		LeashFenceKnotEntity knot = (LeashFenceKnotEntity) (Object) this;
		Vec3 offset = HangingPlaces.OffsetOf(knot.level(), knot.getPos());
		knot.setPosRaw(knot.getX() + offset.x, knot.getY() + offset.y, knot.getZ() + offset.z);
		knot.setBoundingBox(knot.getBoundingBox().move(offset));
	}
}
