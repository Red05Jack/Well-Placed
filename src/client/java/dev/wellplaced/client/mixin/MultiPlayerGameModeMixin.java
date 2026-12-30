package dev.wellplaced.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.wellplaced.client.MinedPartHolder;
import dev.wellplaced.client.PartTarget;
import dev.wellplaced.net.TargetPartPayload;
import dev.wellplaced.part.PartFocus;
import dev.wellplaced.part.PartSlots;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Uses and mines the targeted part instead of the main block. */
@Mixin(MultiPlayerGameMode.class)
abstract class MultiPlayerGameModeMixin implements MinedPartHolder {
	@Shadow
	@Final
	private Minecraft minecraft;
	@Shadow
	private BlockPos destroyBlockPos;

	@Unique
	private int wellplaced$sentSlot = PartSlots.NONE;
	@Unique
	private int wellplaced$destroySlot = PartSlots.NONE;

	@Override
	public int wellplaced$minedSlot(BlockPos pos) {
		return this.destroyBlockPos.equals(pos) ? this.wellplaced$destroySlot : PartSlots.NONE;
	}

	/** Tells the server which part the player wants to pick. */
	@Inject(method = "handlePickItemFromBlock", at = @At("HEAD"))
	private void wellplaced$pickPart(BlockPos pos, boolean includeData, CallbackInfo ci) {
		this.wellplaced$sendTarget(pos);
	}

	@WrapMethod(method = "performUseItemOn")
	private InteractionResult wellplaced$usePart(LocalPlayer player, InteractionHand hand, BlockHitResult hit, Operation<InteractionResult> original) {
		int slot = PartSlots.PartSlotAt(this.minecraft.level, hit);
		return PartFocus.Call(this.minecraft.level, hit.getBlockPos(), slot, () -> original.call(player, hand, hit));
	}

	@WrapMethod(method = "startDestroyBlock")
	private boolean wellplaced$startMiningPart(BlockPos pos, Direction direction, Operation<Boolean> original) {
		int slot = this.wellplaced$sendTarget(pos);
		boolean isStarted = PartFocus.Call(this.minecraft.level, pos, slot, () -> original.call(pos, direction));
		this.wellplaced$destroySlot = slot;
		return isStarted;
	}

	@WrapMethod(method = "continueDestroyBlock")
	private boolean wellplaced$continueMiningPart(BlockPos pos, Direction direction, Operation<Boolean> original) {
		int slot = this.wellplaced$sendTarget(pos);
		return PartFocus.Call(this.minecraft.level, pos, slot, () -> original.call(pos, direction));
	}

	/** Two parts at the same position are different targets. */
	@ModifyReturnValue(method = "sameDestroyTarget", at = @At("RETURN"))
	private boolean wellplaced$comparePart(boolean original, BlockPos pos) {
		return original && PartTarget.SlotAt(pos) == this.wellplaced$destroySlot;
	}

	@Unique
	private int wellplaced$sendTarget(BlockPos pos) {
		int slot = PartTarget.SlotAt(pos);
		boolean isRelevant = slot != PartSlots.NONE || this.wellplaced$sentSlot != PartSlots.NONE;
		if (isRelevant && ClientPlayNetworking.canSend(TargetPartPayload.TYPE)) {
			ClientPlayNetworking.send(new TargetPartPayload(pos, slot));
			this.wellplaced$sentSlot = slot;
		}

		return slot;
	}
}
