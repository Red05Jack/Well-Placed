package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.wellplaced.part.RailHeights;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.MinecartBehavior;
import net.minecraft.world.entity.vehicle.minecart.OldMinecartBehavior;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

/** Keeps minecarts at the real height of the rails. */
@Mixin(OldMinecartBehavior.class)
abstract class OldMinecartBehaviorMixin extends MinecartBehavior {
	private OldMinecartBehaviorMixin(AbstractMinecart minecart) {
		super(minecart);
	}

	@WrapMethod(method = "getPos")
	private @Nullable Vec3 wellplaced$useRailHeight(double x, double y, double z, Operation<@Nullable Vec3> original) {
		Level level = this.level();
		BlockPos lowered = RailHeights.RailAbove(level, x, y, z);
		Vec3 position = original.call(x, lowered == null ? y : lowered.getY(), z);
		if (position == null) {
			return null;
		}

		BlockPos rail = lowered == null ? BlockPos.containing(x, y, z) : lowered;
		rail = level.getBlockState(rail.below()).is(BlockTags.RAILS) ? rail.below() : rail;
		return position.add(0.0, RailHeights.Correction(level, rail, level.getBlockState(rail), x, z), 0.0);
	}

	@WrapMethod(method = "getPosOffs")
	private @Nullable Vec3 wellplaced$findLoweredRail(double x, double y, double z, double offset, Operation<@Nullable Vec3> original) {
		BlockPos lowered = RailHeights.RailAbove(this.level(), x, y, z);
		return original.call(x, lowered == null ? y : lowered.getY(), z, offset);
	}
}
