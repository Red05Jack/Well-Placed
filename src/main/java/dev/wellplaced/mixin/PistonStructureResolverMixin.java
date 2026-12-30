package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.wellplaced.part.PistonLoad;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Keeps pistons from pushing blocks into the lowered half of other blocks. */
@Mixin(PistonStructureResolver.class)
abstract class PistonStructureResolverMixin {
	@Shadow
	@Final
	private boolean extending;
	@Shadow
	@Final
	private Direction pistonDirection;

	@ModifyReturnValue(method = "resolve", at = @At("RETURN"))
	private boolean wellplaced$checkHalves(boolean original) {
		return original && PistonLoad.CanMove((PistonStructureResolver) (Object) this, this.pistonDirection, this.extending);
	}
}
