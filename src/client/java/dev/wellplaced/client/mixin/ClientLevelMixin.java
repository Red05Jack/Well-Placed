package dev.wellplaced.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.wellplaced.part.HangingPlaces;
import dev.wellplaced.part.MainBlockEvents;
import dev.wellplaced.part.Part;
import dev.wellplaced.part.PartFocus;
import dev.wellplaced.part.PartStorage;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Keeps the block prediction away from parts and lets parts create their particles at their real position. */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	@Shadow
	@Final
	private BlockStatePredictionHandler blockStatePredictionHandler;
	@Unique
	private Vec3 wellplaced$mainOffset = Vec3.ZERO;

	@WrapMethod(method = "setBlock")
	private boolean wellplaced$changePart(BlockPos pos, BlockState state, int flags, int limit, Operation<Boolean> original) {
		PartFocus focus = PartFocus.At(this, pos);
		if (focus != null) {
			return focus.SetState(state, flags, limit);
		}

		boolean isChanged = original.call(pos, state, flags, limit);
		if (isChanged && this.blockStatePredictionHandler.isPredicting()) {
			MainBlockEvents.Promote((ClientLevel) (Object) this, pos);
		}

		return isChanged;
	}

	@WrapMethod(method = "doAddParticle")
	private void wellplaced$moveParticle(
		ParticleOptions particle, boolean overrideLimiter, boolean alwaysShow, double x, double y, double z, double xd, double yd, double zd,
		Operation<Void> original
	) {
		PartFocus focus = PartFocus.Active(this);
		Vec3 offset = focus == null ? this.wellplaced$mainOffset : focus.Offset();
		original.call(particle, overrideLimiter, alwaysShow, x + offset.x, y + offset.y, z + offset.z, xd, yd, zd);
	}

	/** A main block that is not in the middle creates its particles at its real position. */
	@WrapOperation(
		method = "doAnimateTick",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;animateTick(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V")
	)
	private void wellplaced$animateMain(
		Block block, BlockState state, Level level, BlockPos pos, RandomSource random, Operation<Void> original
	) {
		this.wellplaced$mainOffset = HangingPlaces.OffsetOf(level, pos);
		original.call(block, state, level, pos, random);
		this.wellplaced$mainOffset = Vec3.ZERO;
	}

	@Inject(method = "doAnimateTick", at = @At("TAIL"))
	private void wellplaced$animateParts(
		int centerX, int centerY, int centerZ, int range, RandomSource random, Block marker, BlockPos.MutableBlockPos pos, CallbackInfo ci
	) {
		ClientLevel level = (ClientLevel) (Object) this;
		for (Part part : PartStorage.Cell(level, pos).Parts()) {
			PartFocus.Run(level, pos, part.Slot(), () -> part.state().getBlock().animateTick(part.state(), level, pos, random));
		}
	}
}
