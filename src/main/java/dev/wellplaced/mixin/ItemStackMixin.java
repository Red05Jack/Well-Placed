package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.wellplaced.part.PartFocus;
import dev.wellplaced.rules.NormalMode;
import dev.wellplaced.slab.VerticalSlabBlock;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

/** Tools and other items work on upright slabs as on the original ones. Players can switch the mod off for what they place. */
@Mixin(ItemStack.class)
abstract class ItemStackMixin {
	@WrapOperation(
		method = "useOn",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/item/Item;useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"
		)
	)
	private InteractionResult wellplaced$useOnSlab(Item item, UseOnContext context, Operation<InteractionResult> original) {
		Level level = context.getLevel();
		BlockState clicked = level.getBlockState(context.getClickedPos());
		return clicked.getBlock() instanceof VerticalSlabBlock && !(item instanceof BlockItem)
			? PartFocus.Disguise(level, context.getClickedPos(), clicked, shown -> original.call(item, context))
			: original.call(item, context);
	}

	@WrapMethod(method = "useOn")
	private InteractionResult wellplaced$useOnNormally(UseOnContext context, Operation<InteractionResult> original) {
		return NormalMode.Use(context.getPlayer(), () -> original.call(context));
	}

	@WrapMethod(method = "use")
	private InteractionResult wellplaced$useNormally(Level level, Player player, InteractionHand hand, Operation<InteractionResult> original) {
		return NormalMode.Use(player, () -> original.call(level, player, hand));
	}
}
