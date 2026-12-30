package dev.wellplaced.part;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Gives equal blocks in one block space their own scheduled ticks. Vanilla only stores one tick per position and block. The exact times are
 * not saved, so after a restart, two equal buttons in one space are released together.
 */
public final class PartTicks {
	private final Map<Key, Long> m_dueTimes = new HashMap<>();

	/** Remembers when a block of a shared space wants its next tick. */
	public void Remember(ServerLevel level, BlockPos pos, Block type, int delay) {
		if (PartStorage.Cell(level, pos).Parts().isEmpty()) {
			return;
		}

		PartFocus focus = PartFocus.At(level, pos);
		int slot = focus == null ? PartSlots.NONE : focus.Slot();
		this.m_dueTimes.putIfAbsent(new Key(pos.immutable(), slot, type), level.getGameTime() + delay);
	}

	/** Ticks the main block and all parts of the type whose time has come. */
	public void Tick(ServerLevel level, BlockPos pos, Block type) {
		if (PartStorage.MainBlock(level, pos).is(type) && this.IsDue(level, pos, PartSlots.NONE, type)) {
			PartStorage.MainBlock(level, pos).tick(level, pos, level.getRandom());
		}

		for (Part part : PartStorage.Cell(level, pos).Parts()) {
			if (part.state().is(type) && this.IsDue(level, pos, part.Slot(), type)) {
				PartFocus.Run(level, pos, part.Slot(), () -> {
					BlockState state = level.getBlockState(pos);
					if (state.is(type)) {
						state.tick(level, pos, level.getRandom());
					}
				});
			}
		}
	}

	/** Whether the block may tick now. If not, vanilla is asked for another tick later. */
	private boolean IsDue(ServerLevel level, BlockPos pos, int slot, Block type) {
		Key key = new Key(pos.immutable(), slot, type);
		long wait = this.m_dueTimes.getOrDefault(key, 0L) - level.getGameTime();
		if (wait > 0) {
			level.getBlockTicks().schedule(level.createTick(pos, type, (int) wait));
			return false;
		}

		this.m_dueTimes.remove(key);
		return true;
	}

	/** Identifies one block in the level. */
	private record Key(BlockPos pos, int slot, Block type) {
	}
}
