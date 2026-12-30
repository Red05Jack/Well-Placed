package dev.wellplaced.slab;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;

/** Places a state that is already decided. */
public final class FixedContext extends BlockPlaceContext {
	private final BlockPos m_pos;
	private final BlockState m_state;
	private final int m_height;

	/** @param height the height that the block space already has in sixteenths of a block, or 0 */
	FixedContext(UseOnContext context, BlockPos pos, BlockState state, int height) {
		super(context);
		this.m_pos = pos;
		this.m_state = state;
		this.m_height = height;
	}

	/** Returns the state to place. */
	public BlockState State() {
		return this.m_state;
	}

	/** Returns the height above the normal position in sixteenths of a block. */
	public int Height() {
		return this.m_height;
	}

	@Override
	public BlockPos getClickedPos() {
		// The constructor of the super class calls this method.
		return this.m_pos == null ? super.getClickedPos() : this.m_pos;
	}

	@Override
	public boolean canPlace() {
		return true;
	}
}
