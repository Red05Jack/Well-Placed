package dev.wellplaced.slab;

import dev.wellplaced.part.HangingPlaces;
import dev.wellplaced.part.PartSlots;
import dev.wellplaced.part.PartStorage;
import dev.wellplaced.part.PlaceTarget;
import dev.wellplaced.part.Seat;
import dev.wellplaced.part.Surface;
import dev.wellplaced.part.TargetContext;
import dev.wellplaced.rules.Feature;
import dev.wellplaced.rules.Rules;
import dev.wellplaced.rules.RuleSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Decides where an upright slab goes and which side it leans on. */
public final class VerticalPlacement {
	/** Moves a hit location off the surface, so it is clearly in front of the clicked face. */
	private static final double SURFACE_NUDGE = 1.0E-3;
	/** Clicks this close to the left or right border of a wall put the slab at that border. */
	private static final double BORDER = 0.25;

	private VerticalPlacement() {
	}

	/** Returns the ways to place the slab, which may be none, or null if the slab is not placed upright. */
	public static @Nullable List<BlockPlaceContext> Choose(UseOnContext context, Block block) {
		Level level = context.getLevel();
		RuleSet rules = Rules.Of(level);
		VerticalSlabBlock form = VerticalSlabs.FormOf(block);
		if (form == null || !rules.IsEnabled(Feature.VERTICAL_SLABS) || rules.blocked().Matches(block.defaultBlockState())) {
			return null;
		}

		Direction face = context.getClickedFace();
		Vec3 outside = context.getClickLocation().add(face.getUnitVec3().scale(SURFACE_NUDGE));
		BlockPos host = BlockPos.containing(outside);
		boolean isInside = host.equals(context.getClickedPos());
		Player player = context.getPlayer();
		boolean isWanted = player != null && VerticalMode.IsActive(player);
		BlockState main = PartStorage.MainBlock(level, host);
		Vec3 point = outside.subtract(Vec3.atLowerCornerOf(host));
		if (main.getBlock() instanceof VerticalSlabBlock && (isWanted || isInside) && IsInOpenHalf(main, point)) {
			return Fill(context, form, host, point);
		}

		boolean isMixing = isInside && PartSlots.IsHalf(main) && player != null && player.isSecondaryUseActive();
		if (!isWanted || isMixing) {
			return null;
		}

		BlockPos pos = FreeSpace(context);
		if (pos == null) {
			return List.of();
		}

		boolean isInWater = level.getFluidState(pos).isSourceOfType(Fluids.WATER);
		Direction facing = SideFor(context, outside.subtract(Vec3.atLowerCornerOf(pos)));
		return List.of(new FixedContext(context, pos, form.defaultBlockState().setValue(VerticalSlabBlock.FACING, facing).setValue(VerticalSlabBlock.WATERLOGGED, isInWater), 0));
	}

	/** Whether the point is not above the edge of the slab, which happens when the slab stands lower than normal. */
	private static boolean IsInOpenHalf(BlockState upright, Vec3 point) {
		return point.subtract(0.5, 0.5, 0.5).dot(upright.getValue(VerticalSlabBlock.FACING).getUnitVec3()) < 0.0;
	}

	/** Returns the open half of a space that contains an upright slab. The same slab closes it to a normal block. */
	private static List<BlockPlaceContext> Fill(UseOnContext context, VerticalSlabBlock form, BlockPos pos, Vec3 point) {
		Level level = context.getLevel();
		BlockState main = PartStorage.MainBlock(level, pos);
		if (main.is(form) && PartStorage.Cell(level, pos).Parts().isEmpty()) {
			BlockState whole = form.SlabState(main).setValue(SlabBlock.TYPE, SlabType.DOUBLE).setValue(SlabBlock.WATERLOGGED, false);
			return List.of(new FixedContext(context, pos, whole, (int) (HangingPlaces.OffsetOf(level, pos).y * 2 * Seat.HALF)));
		}

		RuleSet rules = Rules.Of(level);
		if (!rules.IsEnabled(Feature.MIXED_SLABS) || rules.blocked().Matches(main)) {
			return List.of();
		}

		Surface open = new Surface(main.getValue(VerticalSlabBlock.FACING).getOpposite(), 0);
		return List.of(new TargetContext(context, PlaceTarget.Of(pos, open, point, PartSlots.BlockingShape(level, pos), Shapes.block())));
	}

	/** Returns the block space that a normal block would get, or null if it is not free. Slabs never make room for an upright one. */
	private static @Nullable BlockPos FreeSpace(UseOnContext context) {
		Level level = context.getLevel();
		BlockPos clicked = context.getClickedPos();
		BlockPlaceContext normal = new BlockPlaceContext(context);
		if (IsReplaceable(PartStorage.MainBlock(level, clicked), normal)) {
			return clicked;
		}

		BlockPos next = clicked.relative(context.getClickedFace());
		return IsReplaceable(PartStorage.MainBlock(level, next), normal) ? next : null;
	}

	/** Whether a new block can take the place of the block. */
	private static boolean IsReplaceable(BlockState state, BlockPlaceContext context) {
		return !(state.getBlock() instanceof SlabBlock) && state.canBeReplaced(context);
	}

	/** An upright slab continues straight when its edge is clicked. Otherwise, the slab goes to the side next to the click. */
	private static Direction SideFor(UseOnContext context, Vec3 point) {
		Direction face = context.getClickedFace();
		BlockState clicked = context.getLevel().getBlockState(context.getClickedPos());
		if (clicked.getBlock() instanceof VerticalSlabBlock && clicked.getValue(VerticalSlabBlock.FACING).getAxis() != face.getAxis()) {
			return clicked.getValue(VerticalSlabBlock.FACING);
		}

		if (face.getAxis().isVertical()) {
			return Direction.getApproximateNearest(point.x - 0.5, 0.0, point.z - 0.5);
		}

		Direction right = face.getClockWise();
		double toRight = point.subtract(0.5, 0.5, 0.5).dot(right.getUnitVec3()) + 0.5;
		return toRight < BORDER ? right.getOpposite() : toRight > 1.0 - BORDER ? right : face.getOpposite();
	}
}
