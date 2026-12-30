package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.wellplaced.part.RailHeights;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

/** Lets minecarts find lowered rails. */
@Mixin(AbstractMinecart.class)
abstract class AbstractMinecartMixin {
	@ModifyReturnValue(method = "getCurrentBlockPosOrRailBelow", at = @At("RETURN"))
	private BlockPos wellplaced$findLoweredRail(BlockPos original) {
		AbstractMinecart cart = (AbstractMinecart) (Object) this;
		BlockPos rail = RailHeights.RailAbove(cart.level(), cart.getX(), cart.getY(), cart.getZ());
		return rail == null ? original : rail;
	}
}
