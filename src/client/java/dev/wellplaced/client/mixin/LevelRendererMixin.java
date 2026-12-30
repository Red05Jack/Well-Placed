package dev.wellplaced.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.wellplaced.client.CrackOffset;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.BlockBreakingRenderState;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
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

	/** Turns the cracks in the same way as the picture of the lever, see PartHostModel. */
	@Inject(
		method = "submitBlockDestroyAnimation",
		at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(Lnet/minecraft/world/phys/Vec3;)V", shift = At.Shift.AFTER)
	)
	private void wellplaced$turnCracks(CallbackInfo info, @Local(argsOnly = true) PoseStack poseStack, @Local BlockBreakingRenderState state) {
		Direction.Axis axis = state.getData(CrackOffset.TURN_AXIS);
		if (axis != null) {
			poseStack.translate(0.5, 0.5, 0.5);
			poseStack.rotate(axis == Direction.Axis.X ? Axis.XP.rotationDegrees(-90.0F) : Axis.ZP.rotationDegrees(90.0F));
			poseStack.translate(-0.5, -0.5, -0.5);
		}
	}
}
