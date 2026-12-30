package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.wellplaced.part.PartCell;
import dev.wellplaced.part.PartStorage;
import dev.wellplaced.part.Rows;
import net.minecraft.commands.arguments.blocks.BlockInput;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;

/** Lets commands such as setblock and fill replace the whole block space, not only the main block. */
@Mixin(BlockInput.class)
abstract class BlockInputMixin {
	@WrapMethod(method = "place")
	private boolean wellplaced$replaceParts(ServerLevel level, BlockPos pos, int flags, Operation<Boolean> original) {
		boolean isShared = !PartStorage.Cell(level, pos).IsEmpty();
		if (!isShared) {
			return original.call(level, pos, flags);
		}

		PartStorage.SetCell(level, pos, PartCell.EMPTY);
		original.call(level, pos, flags);
		Rows.RefreshAround(level, pos);
		return true;
	}
}
