package dev.wellplaced.mixin;

import dev.wellplaced.part.PartFocus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Keeps a focused part from reaching the client as the main block. */
@Mixin(ClientboundBlockUpdatePacket.class)
abstract class ClientboundBlockUpdatePacketMixin {
	@ModifyVariable(
		method = "<init>(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V",
		at = @At(value = "INVOKE", target = "Ljava/lang/Object;<init>()V", shift = At.Shift.AFTER),
		argsOnly = true
	)
	private BlockState wellplaced$sendMainBlock(BlockState state, BlockPos pos) {
		return PartFocus.StateForPacket(pos, state);
	}
}
