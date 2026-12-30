package dev.wellplaced.part;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;

/** Lets a block choose its state for a place that is already decided. */
public final class TargetContext extends BlockPlaceContext {
	private final PlaceTarget m_target;

	/** Creates the context for placing a block at the target. */
	public TargetContext(UseOnContext context, PlaceTarget target) {
		super(context);
		this.m_target = target;
	}

	/** Returns the place in the shared space. */
	public PlaceTarget Target() {
		return this.m_target;
	}

	/** Returns the direction to the surface that will carry the block. */
	public Direction Support() {
		return this.m_target.surface().support();
	}

	@Override
	public BlockPos getClickedPos() {
		// The constructor of the super class calls this method.
		return this.m_target == null ? super.getClickedPos() : this.m_target.pos();
	}

	@Override
	public Direction getClickedFace() {
		return this.m_target == null ? super.getClickedFace() : this.Support().getOpposite();
	}

	@Override
	public boolean canPlace() {
		return true;
	}

	@Override
	public boolean replacingClickedOnBlock() {
		return false;
	}

	@Override
	public Direction getNearestLookingDirection() {
		return this.Support();
	}

	@Override
	public Direction getNearestLookingVerticalDirection() {
		return this.Support().getAxis().isVertical() ? this.Support() : super.getNearestLookingVerticalDirection();
	}

	@Override
	public Direction[] getNearestLookingDirections() {
		return new Direction[] {this.Support()};
	}
}
