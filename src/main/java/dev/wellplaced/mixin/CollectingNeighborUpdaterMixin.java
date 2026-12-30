package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.wellplaced.part.PartFocus;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.redstone.CollectingNeighborUpdater;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Neighbor updates reach the main block first, which passes them on to its parts. */
@Mixin(CollectingNeighborUpdater.class)
abstract class CollectingNeighborUpdaterMixin {
	@Shadow
	@Final
	private Level level;

	@WrapMethod(method = "runUpdates")
	private void wellplaced$leaveFocus(Operation<Void> original) {
		PartFocus.Suspend(this.level, original::call);
	}
}
