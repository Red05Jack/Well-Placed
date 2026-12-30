package dev.wellplaced.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.wellplaced.client.CrackOffset;
import dev.wellplaced.client.MinedPartHolder;
import dev.wellplaced.client.PartTarget;
import dev.wellplaced.part.Part;
import dev.wellplaced.part.PartSlots;
import dev.wellplaced.part.PartStorage;
import dev.wellplaced.part.SmallBlocks;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.BlockBreakingRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

/** Outlines only the targeted part. */
@Mixin(LevelExtractor.class)
abstract class LevelExtractorMixin {
	@WrapMethod(method = "extractBlockOutline")
	private void wellplaced$outlinePart(Camera camera, LevelRenderState state, Operation<Void> original) {
		PartTarget.RunFocused(() -> original.call(camera, state));
	}

	/** Draws the cracks on the part that the player mines. */
	@WrapOperation(
		method = "extractBlockDestroyAnimation",
		at = @At(value = "NEW", target = "(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Lnet/minecraft/client/renderer/state/level/BlockBreakingRenderState;")
	)
	private BlockBreakingRenderState wellplaced$crackPart(BlockPos pos, BlockState main, int progress, Operation<BlockBreakingRenderState> original) {
		Minecraft minecraft = Minecraft.getInstance();
		int slot = ((MinedPartHolder) minecraft.gameMode).wellplaced$minedSlot(pos);
		Part part = slot == PartSlots.NONE ? null : PartStorage.Cell(minecraft.level, pos).PartIn(slot);
		if (part == null) {
			part = PartStorage.PlacedMain(minecraft.level, pos, main);
		}

		if (part == null || PartStorage.Cell(minecraft.level, pos).IsEmpty()) {
			return original.call(pos, main, progress);
		}

		BlockBreakingRenderState state = original.call(pos, part.state(), progress);
		state.setData(CrackOffset.KEY, part.Offset().subtract(part.state().getOffset(pos)));
		if (part.IsTurned()) {
			state.setData(CrackOffset.TURN_AXIS, SmallBlocks.Support(part.state()).getAxis());
		}

		return state;
	}
}
