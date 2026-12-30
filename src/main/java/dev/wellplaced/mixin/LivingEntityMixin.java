package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.wellplaced.part.HangingPlaces;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

/** Lets sleepers lie on a bed that stands on a slab. */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	@WrapMethod(method = "setPosToBed(DLnet/minecraft/core/BlockPos;)V")
	private void wellplaced$useBedHeight(double sleepHeight, BlockPos pos, Operation<Void> original) {
		original.call(sleepHeight + HangingPlaces.OffsetOf(((LivingEntity) (Object) this).level(), pos).y, pos);
	}
}
