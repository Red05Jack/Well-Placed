package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.wellplaced.part.MainBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

/** A tree may remove the sapling for a moment before it grows. */
@Mixin(BoneMealItem.class)
abstract class BoneMealItemMixin {
	@WrapMethod(method = "growCrop")
	private static boolean wellplaced$postponeGrowth(ItemStack stack, Level level, BlockPos pos, Operation<Boolean> original) {
		return level instanceof ServerLevel serverLevel
			? MainBlockEvents.Postpone(serverLevel, () -> original.call(stack, level, pos))
			: original.call(stack, level, pos);
	}
}
