package dev.wellplaced.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.wellplaced.client.MovedParts;
import dev.wellplaced.part.HangingPlaces;
import dev.wellplaced.part.PartStorage;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.blockentity.PistonHeadRenderer;
import net.minecraft.client.renderer.blockentity.state.PistonHeadRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Draws the parts of a block while a piston moves it. */
@Mixin(PistonHeadRenderer.class)
abstract class PistonHeadRendererMixin {
	@Shadow
	private static MovingBlockRenderState createMovingBlock(BlockPos pos, BlockState state, Holder<Biome> biome, ClientLevel level) {
		throw new AssertionError();
	}

	@Inject(
		method = "extractRenderState(Lnet/minecraft/world/level/block/piston/PistonMovingBlockEntity;Lnet/minecraft/client/renderer/blockentity/state/PistonHeadRenderState;FLnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V",
		at = @At("TAIL")
	)
	private void wellplaced$extractParts(
		PistonMovingBlockEntity entity, PistonHeadRenderState state, float partialTicks, Vec3 camera,
		ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress, CallbackInfo ci
	) {
		if (!(entity.getLevel() instanceof ClientLevel level) || state.block == null) {
			return;
		}

		BlockPos start = state.block.blockPos;
		Vec3 main = HangingPlaces.OffsetOf(level, entity.getBlockPos());
		List<MovedParts.Entry> entries = PartStorage.Cell(level, entity.getBlockPos()).Parts().stream()
			.map(part -> new MovedParts.Entry(createMovingBlock(start, part.state(), level.getBiome(start), level), part.Offset().subtract(main)))
			.toList();
		state.setData(MovedParts.KEY, new MovedParts(entries));
	}

	@Inject(
		method = "submit(Lnet/minecraft/client/renderer/blockentity/state/PistonHeadRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
		at = @At("TAIL")
	)
	private void wellplaced$submitParts(
		PistonHeadRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci
	) {
		for (MovedParts.Entry entry : state.getDataOrDefault(MovedParts.KEY, MovedParts.NONE).entries()) {
			poseStack.pushPose();
			poseStack.translate(state.xOffset + entry.offset().x, state.yOffset + entry.offset().y, state.zOffset + entry.offset().z);
			collector.submitMovingBlock(poseStack, entry.block(), 0);
			poseStack.popPose();
		}
	}
}
