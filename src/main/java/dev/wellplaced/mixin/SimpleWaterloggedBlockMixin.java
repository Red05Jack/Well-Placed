package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.wellplaced.part.PartSlots;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

/** Two slabs that fill a block space together leave no room for water. */
@Mixin(SimpleWaterloggedBlock.class)
interface SimpleWaterloggedBlockMixin {
	@ModifyReturnValue(method = "canPlaceLiquid", at = @At("RETURN"))
	private boolean wellplaced$needRoom(boolean original, @Nullable LivingEntity user, BlockGetter getter, BlockPos pos) {
		return original && !(getter instanceof Level level && PartSlots.IsFull(level, pos));
	}
}
