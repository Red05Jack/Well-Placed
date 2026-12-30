package dev.wellplaced.client;

import dev.wellplaced.part.PartFocus;
import dev.wellplaced.part.PartSlots;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Finds the part under the crosshair. */
public final class PartTarget {
	private PartTarget() {
	}

	/** Returns the targeted slot at the position, or NONE if something else is targeted. */
	public static int SlotAt(BlockPos pos) {
		Minecraft minecraft = Minecraft.getInstance();
		boolean isTargeted = minecraft.level != null
			&& minecraft.hitResult instanceof BlockHitResult hit
			&& hit.getType() != HitResult.Type.MISS
			&& hit.getBlockPos().equals(pos);
		return isTargeted ? PartSlots.PartSlotAt(minecraft.level, (BlockHitResult) minecraft.hitResult) : PartSlots.NONE;
	}

	/** Runs the action with the targeted part in focus. Without a targeted part, the action runs normally. */
	public static void RunFocused(Runnable action) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level != null && minecraft.hitResult instanceof BlockHitResult hit) {
			PartFocus.Run(minecraft.level, hit.getBlockPos(), SlotAt(hit.getBlockPos()), action);
		} else {
			action.run();
		}
	}
}
