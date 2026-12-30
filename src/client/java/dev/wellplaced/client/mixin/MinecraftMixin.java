package dev.wellplaced.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.wellplaced.client.PartTarget;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;

/** Shows the mining effects of the targeted part instead of the main block. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@WrapMethod(method = "continueAttack")
	private void wellplaced$minePart(boolean down, Operation<Void> original) {
		PartTarget.RunFocused(() -> original.call(down));
	}
}
