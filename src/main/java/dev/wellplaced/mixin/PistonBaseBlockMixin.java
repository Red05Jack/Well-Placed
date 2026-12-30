package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.llamalad7.mixinextras.sugar.Share;
import dev.wellplaced.part.MainBlockEvents;
import dev.wellplaced.part.PistonLoad;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Mixin;

/** Pistons crush all small blocks in their way, and pushed blocks keep their height and their parts. */
@Mixin(PistonBaseBlock.class)
abstract class PistonBaseBlockMixin {
	@ModifyExpressionValue(
		method = "moveBlocks",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/piston/PistonStructureResolver;getToDestroy()Ljava/util/List;")
	)
	private List<BlockPos> wellplaced$crushParts(List<BlockPos> destroyed, Level level) {
		if (level instanceof ServerLevel serverLevel) {
			destroyed.forEach(pos -> MainBlockEvents.DropAll(serverLevel, pos));
		}

		return destroyed;
	}

	/** The data has to leave before the blocks do, or it would drop. */
	@WrapOperation(
		method = "moveBlocks",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/piston/PistonStructureResolver;getToPush()Ljava/util/List;")
	)
	private List<BlockPos> wellplaced$takeOff(
		PistonStructureResolver resolver, Operation<List<BlockPos>> original, Level level, @Share("load") LocalRef<PistonLoad> load
	) {
		List<BlockPos> pushed = original.call(resolver);
		load.set(PistonLoad.TakeOff(level, pushed));
		return pushed;
	}

	@Inject(method = "moveBlocks", at = @At(value = "RETURN", ordinal = 1))
	private void wellplaced$putDown(
		Level level, BlockPos pistonPos, Direction direction, boolean isExtending, CallbackInfoReturnable<Boolean> cir,
		@Share("load") LocalRef<PistonLoad> load
	) {
		load.get().PutDown(level, isExtending ? direction : direction.getOpposite());
		if (isExtending) {
			PistonLoad.PlaceHead(level, pistonPos, direction);
		}
	}
}
