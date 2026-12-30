package dev.wellplaced.mixin;

import dev.wellplaced.part.PartTicksHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.ticks.TickPriority;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Mixin;

/** Remembers which block of a shared space asked for a tick. */
@Mixin(ScheduledTickAccess.class)
interface ScheduledTickAccessMixin {
	@Inject(method = "scheduleTick(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;I)V", at = @At("HEAD"))
	private void wellplaced$remember(BlockPos pos, Block type, int delay, CallbackInfo ci) {
		if (this instanceof PartTicksHolder holder) {
			holder.wellplaced$partTicks().Remember((ServerLevel) this, pos, type, delay);
		}
	}

	@Inject(
		method = "scheduleTick(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;ILnet/minecraft/world/ticks/TickPriority;)V",
		at = @At("HEAD")
	)
	private void wellplaced$rememberPriority(BlockPos pos, Block type, int delay, TickPriority priority, CallbackInfo ci) {
		this.wellplaced$remember(pos, type, delay, ci);
	}
}
