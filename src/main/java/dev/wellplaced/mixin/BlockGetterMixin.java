package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.wellplaced.part.Spaces;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

/** Lets rays hit blocks that reach out of their block space. */
@Mixin(BlockGetter.class)
interface BlockGetterMixin {
	@ModifyReturnValue(method = "clip", at = @At("RETURN"))
	private BlockHitResult wellplaced$hitProtruding(BlockHitResult original, ClipContext context) {
		return this instanceof Level level ? Spaces.Clip(level, context, original) : original;
	}
}
