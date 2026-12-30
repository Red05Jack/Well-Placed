package dev.wellplaced.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.wellplaced.part.HangingPlaces;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;

/** Draws chests, moving pistons, and similar blocks at their real height. */
@Mixin(BlockEntityRenderDispatcher.class)
abstract class BlockEntityRenderDispatcherMixin {
	@WrapMethod(method = "submit")
	private <S extends BlockEntityRenderState> void wellplaced$submitMoved(
		S state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera, Operation<Void> original
	) {
		ClientLevel level = Minecraft.getInstance().level;
		Vec3 offset = level == null ? Vec3.ZERO : HangingPlaces.OffsetOf(level, state.blockPos);
		if (offset.equals(Vec3.ZERO)) {
			original.call(state, poseStack, collector, camera);
			return;
		}

		poseStack.pushPose();
		poseStack.translate(offset.x, offset.y, offset.z);
		original.call(state, poseStack, collector, camera);
		poseStack.popPose();
	}
}
