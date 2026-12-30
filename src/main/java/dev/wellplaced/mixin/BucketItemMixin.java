package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.wellplaced.part.MainBlockEvents;
import dev.wellplaced.part.PartSlots;
import dev.wellplaced.rules.Feature;
import dev.wellplaced.rules.Rules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** A bucket destroys the block in its way before it pours. */
@Mixin(BucketItem.class)
abstract class BucketItemMixin {
	@WrapMethod(method = "emptyContents")
	private boolean wellplaced$postponePouring(
		@Nullable LivingEntity user, Level level, BlockPos pos, @Nullable BlockHitResult hit, Operation<Boolean> original
	) {
		return level instanceof ServerLevel serverLevel
			? MainBlockEvents.Postpone(serverLevel, () -> original.call(user, level, pos, hit))
			: original.call(user, level, pos, hit);
	}

	/** Water on an upper slab goes above it, unless the player sneaks. */
	@ModifyExpressionValue(
		method = "use",
		at = @At(value = "CONSTANT", args = "classValue=net/minecraft/world/level/block/LiquidBlockContainer")
	)
	private boolean wellplaced$pourAbove(boolean original, Level level, Player player, @Local BlockHitResult hit) {
		return original && (player.isShiftKeyDown() || !wellplaced$isOnUpperSlab(level, hit));
	}

	/** Sneaking pours next to a block in the normal game. On an upper slab, that is already the case without sneaking, so it is reversed. */
	@ModifyExpressionValue(
		method = "emptyContents",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isShiftKeyDown()Z")
	)
	private boolean wellplaced$pourInto(boolean original, @Nullable LivingEntity user, Level level, BlockPos pos, @Nullable BlockHitResult hit) {
		return original && (hit == null || !wellplaced$isOnUpperSlab(level, hit));
	}

	@Unique
	private static boolean wellplaced$isOnUpperSlab(Level level, BlockHitResult hit) {
		BlockState clicked = level.getBlockState(hit.getBlockPos());
		boolean isUpperSlab = PartSlots.IsLyingHalf(clicked) && clicked.getValue(SlabBlock.TYPE) == SlabType.TOP;
		return isUpperSlab && hit.getDirection() == Direction.UP
			&& Rules.Of(level).IsEnabled(Feature.WATER_ABOVE_SLABS) && !Rules.Of(level).blocked().Matches(clicked);
	}
}
