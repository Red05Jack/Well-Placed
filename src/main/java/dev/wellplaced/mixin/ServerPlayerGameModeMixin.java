package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.wellplaced.part.Octants;
import dev.wellplaced.part.PartFocus;
import dev.wellplaced.part.PartSlots;
import dev.wellplaced.part.PartTargetHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Lets players use and mine single parts. The high priority puts this around the mixins of other mods, so that they see the part. */
@Mixin(value = ServerPlayerGameMode.class, priority = 1500)
abstract class ServerPlayerGameModeMixin implements PartTargetHolder {
	@Shadow
	protected ServerLevel level;
	@Shadow
	private BlockPos destroyPos;
	@Shadow
	private boolean hasDelayedDestroy;
	@Shadow
	private BlockPos delayedDestroyPos;

	@Unique
	private BlockPos wellplaced$targetPos = BlockPos.ZERO;
	@Unique
	private int wellplaced$targetSlot = PartSlots.NONE;
	@Unique
	private int wellplaced$destroySlot = PartSlots.NONE;
	@Unique
	private int wellplaced$delayedDestroySlot = PartSlots.NONE;

	@Override
	public void wellplaced$setTarget(BlockPos pos, int slot) {
		this.wellplaced$targetPos = pos;
		this.wellplaced$targetSlot = slot >= 0 && slot < Octants.COUNT ? slot : PartSlots.NONE;
	}

	@Override
	public int wellplaced$targetSlot(BlockPos pos) {
		return this.wellplaced$targetPos.equals(pos) ? this.wellplaced$targetSlot : PartSlots.NONE;
	}

	@WrapMethod(method = "useItemOn")
	private InteractionResult wellplaced$usePart(
		ServerPlayer player, Level level, ItemStack stack, InteractionHand hand, BlockHitResult hit, Operation<InteractionResult> original
	) {
		return PartFocus.Call(level, hit.getBlockPos(), PartSlots.PartSlotAt(level, hit), () -> original.call(player, level, stack, hand, hit));
	}

	@WrapMethod(method = "handleBlockBreakAction")
	private void wellplaced$minePart(
		BlockPos pos, ServerboundPlayerActionPacket.Action action, Direction direction, int maxY, int sequence, Operation<Void> original
	) {
		int slot = this.wellplaced$targetSlot(pos);
		boolean wasDelayed = this.hasDelayedDestroy;
		if (action == ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK) {
			this.wellplaced$destroySlot = slot;
		}

		PartFocus.Run(this.level, pos, slot, () -> original.call(pos, action, direction, maxY, sequence));
		if (!wasDelayed && this.hasDelayedDestroy) {
			this.wellplaced$delayedDestroySlot = slot;
		}
	}

	@WrapMethod(method = "tick")
	private void wellplaced$tickMiningOfPart(Operation<Void> original) {
		BlockPos pos = this.hasDelayedDestroy ? this.delayedDestroyPos : this.destroyPos;
		int slot = this.hasDelayedDestroy ? this.wellplaced$delayedDestroySlot : this.wellplaced$destroySlot;
		PartFocus.Run(this.level, pos, slot, original::call);
	}
}
