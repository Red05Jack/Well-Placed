package dev.wellplaced.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.wellplaced.client.CrackOffset;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.BlockBreakingRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

/** Draws the mining cracks where the mined block really is. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	@ModifyExpressionValue(
		method = "submitBlockDestroyAnimation",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getOffset(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/Vec3;")
	)
	private Vec3 wellplaced$moveCracks(Vec3 original, @Local BlockBreakingRenderState state) {
		return original.add(state.getDataOrDefault(CrackOffset.KEY, Vec3.ZERO));
	}
}
