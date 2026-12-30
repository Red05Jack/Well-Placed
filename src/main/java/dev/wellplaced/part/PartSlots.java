package dev.wellplaced.part;

import dev.wellplaced.rules.Feature;
import dev.wellplaced.rules.Rules;
import dev.wellplaced.rules.RuleSet;
import dev.wellplaced.slab.VerticalSlabBlock;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Connects clicks and main blocks with parts. A slot is the lowest octant of a part. */
public final class PartSlots {
	/** Stands for the main block. */
	public static final int NONE = -1;

	/** Moves a hit location off the surface, so it is clearly inside or outside of the hit shape. */
	private static final double SURFACE_NUDGE = 1.0E-3;

	private PartSlots() {
	}

	/** Whether parts can stand in the space of the main block. */
	public static boolean CanHoldParts(Level level, BlockPos pos, BlockState main) {
		return SmallBlocks.CanShare(main) || SmallBlocks.IsRow(main.getBlock()) || CarriesParts(level, pos, main);
	}

	/** Whether the main block itself carries parts, because it only fills some halves of its space. */
	public static boolean CarriesParts(Level level, BlockPos pos, BlockState main) {
		if (main.getBlock() instanceof StairBlock || IsHalf(main)) {
			return true;
		}

		Part moved = SmallBlocks.CanShare(main) ? null : PartStorage.PlacedMain(level, pos, main);
		return moved != null && Math.abs(moved.shift().getY()) == Seat.HALF && Block.isShapeFullBlock(SmallBlocks.Outline(main));
	}

	/** Whether the state is a single slab, lying or upright. */
	public static boolean IsHalf(BlockState state) {
		return state.getBlock() instanceof VerticalSlabBlock || IsLyingHalf(state);
	}

	/** Whether the state is a single slab at the floor or the ceiling. */
	public static boolean IsLyingHalf(BlockState state) {
		return state.getBlock() instanceof SlabBlock && state.getValue(SlabBlock.TYPE) != SlabType.DOUBLE;
	}

	/** Whether the space only contains something that disappears when a block is placed. */
	public static boolean IsOpen(BlockState main) {
		return main.isAir() || main.getBlock() instanceof LiquidBlock || main.canBeReplaced() && !SmallBlocks.CanShare(main) && !IsHalf(main);
	}

	/** Whether the part still has its space and, if the main block carries it, its support. */
	public static boolean CanKeep(Level level, BlockPos pos, BlockState main, Part part) {
		Part row = Rows.MainAs(level, pos, main);
		if (row != null) {
			return Stacks.IsAtBorder(level, pos, part) && (part.octants() & row.octants()) == 0;
		}

		if (!CarriesParts(level, pos, main)) {
			return SmallBlocks.CanShare(main) && Stacks.IsAtBorder(level, pos, part);
		}

		Surface surface = Surface.Of(part);
		PlaceTarget target = PlaceTarget.Of(pos, surface, Vec3.ZERO, Spaces.Main(level, pos), Shapes.block());
		int quadrants = surface.QuadrantsOf(part.octants());
		return (part.octants() & target.blocked()) == 0 && (quadrants & ~target.carrying()) == 0;
	}

	/** Returns the places that a click with the block can lead to, the best one first. Without a place, the block is placed normally. */
	public static List<PlaceTarget> TargetsAt(Level level, BlockHitResult hit, Block placed) {
		RuleSet rules = Rules.Of(level);
		BlockState state = placed.defaultBlockState();
		boolean isHalf = placed instanceof SlabBlock;
		if (SmallBlocks.IsRow(placed)) {
			return RowTargets.At(level, hit, state);
		}

		if (!isHalf && !SmallBlocks.CanShare(state)
			|| rules.blocked().Matches(PartStorage.MainBlock(level, hit.getBlockPos()))
			|| rules.blocked().Matches(state)) {
			return List.of();
		}

		Part item = ItemAt(level, hit);
		if (!isHalf && item != null && SmallBlocks.CanShare(item.state())) {
			return rules.IsEnabled(Feature.SMALL_BLOCKS) ? TargetsAtItem(level, hit, item) : List.of();
		}

		Part row = isHalf || item != null ? null : RowTargets.RowAt(level, hit);
		if (row != null && (RowShape.IsMoved(row.shift()) || Math.abs(row.shift().getY()) == Seat.HALF) && hit.getDirection().getAxis().isVertical()) {
			return TargetsOnRow(level, hit, row);
		}

		Vec3 outside = hit.getLocation().add(hit.getDirection().getUnitVec3().scale(SURFACE_NUDGE));
		BlockPos host = BlockPos.containing(outside);
		Vec3 point = outside.subtract(Vec3.atLowerCornerOf(host));
		Surface clicked = Surface.At(hit.getDirection(), point);
		if (rules.blocked().Matches(PartStorage.MainBlock(level, host))) {
			return List.of();
		}

		if (isHalf) {
			return rules.IsEnabled(Feature.MIXED_SLABS) ? HalvesIn(level, host, point, placed) : List.of();
		}

		return AllowsSharing(level, rules, host, clicked) ? TargetsIn(level, host, clicked, point) : List.of();
	}

	/** Whether blocks fill the whole space together, so there is no room for water. */
	public static boolean IsFull(Level level, BlockPos pos) {
		return !PartStorage.Cell(level, pos).Parts().isEmpty() && Octants.Filled(Spaces.Solid(level, pos)) == Octants.ALL;
	}

	/** Returns the slot of the part whose hitbox was hit, or NONE if the main block was hit. */
	public static int PartSlotAt(Level level, BlockHitResult hit) {
		Vec3 point = LocalPoint(hit, -SURFACE_NUDGE);
		for (Part part : PartStorage.Cell(level, hit.getBlockPos()).Parts()) {
			for (AABB box : part.Outline().toAabbs()) {
				if (box.contains(point)) {
					return part.Slot();
				}
			}
		}

		return NONE;
	}

	/** Returns the small block that was hit, or null if something else was hit. */
	public static @Nullable Part ItemAt(Level level, BlockHitResult hit) {
		int slot = PartSlotAt(level, hit);
		return slot == NONE ? PartStorage.MainPart(level, hit.getBlockPos()) : PartStorage.Cell(level, hit.getBlockPos()).PartIn(slot);
	}

	/** Returns the shape that keeps parts out of the space. Small main blocks give way instead. */
	public static VoxelShape BlockingShape(Level level, BlockPos pos) {
		BlockState main = PartStorage.MainBlock(level, pos);
		VoxelShape protruding = Spaces.Protruding(level, pos, false);
		return SmallBlocks.CanShare(main) || SmallBlocks.IsRow(main.getBlock()) ? protruding : Shapes.or(Spaces.Main(level, pos), protruding);
	}

	/** Blocks on a fence that is not at its normal position stand exactly on its post. */
	private static List<PlaceTarget> TargetsOnRow(Level level, BlockHitResult hit, Part row) {
		Direction face = hit.getDirection();
		BlockPos next = hit.getBlockPos().relative(face);
		boolean isFree = row.EndsAt(face) && (IsOpen(PartStorage.MainBlock(level, next)) || CanHoldParts(level, next, PartStorage.MainBlock(level, next)));
		Vec3 point = LocalPoint(hit, SURFACE_NUDGE).subtract(face.getUnitVec3());
		return isFree ? List.of(PlaceTarget.On(next, face.getOpposite(), point, BlockingShape(level, next), row)) : List.of();
	}

	/** A click on the end of a chain continues the stack. All other clicks lead to a place next to the block. */
	private static List<PlaceTarget> TargetsAtItem(Level level, BlockHitResult hit, Part item) {
		BlockPos pos = hit.getBlockPos();
		Direction face = hit.getDirection();
		Vec3 point = LocalPoint(hit, SURFACE_NUDGE);
		List<PlaceTarget> beside = TargetsIn(level, pos, Surface.Of(item), point);
		boolean isEnd = item.EndsAt(face) && item.state().isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, face, SupportType.CENTER);
		if (!isEnd) {
			return beside;
		}

		BlockPos next = pos.relative(face);
		BlockState nextMain = PartStorage.MainBlock(level, next);
		boolean isNormal = IsOpen(nextMain) && PartStorage.Cell(level, pos).IsEmpty();
		if (isNormal || !IsOpen(nextMain) && !CanHoldParts(level, next, nextMain)) {
			return List.of();
		}

		PlaceTarget stacked = PlaceTarget.On(next, face.getOpposite(), point.subtract(face.getUnitVec3()), BlockingShape(level, next), item);
		return Stream.concat(Stream.of(stacked), beside.stream()).toList();
	}

	/** Returns the surface and, if a wall was clicked, also the floor and the ceiling, because not every block can hang on a wall. */
	private static List<PlaceTarget> TargetsIn(Level level, BlockPos pos, Surface clicked, Vec3 point) {
		Stream<Surface> surfaces = Stream.of(clicked);
		if (clicked.support().getAxis().isHorizontal()) {
			surfaces = Stream.of(clicked, new Surface(Direction.DOWN, 1), new Surface(Direction.DOWN, 0), new Surface(Direction.UP, 0), new Surface(Direction.UP, 1));
		}

		VoxelShape blocking = BlockingShape(level, pos);
		return surfaces.map(surface -> {
			BlockPos behind = pos.relative(surface.support());
			return PlaceTarget.Of(pos, surface, point, blocking, Spaces.Solid(level, behind));
		}).filter(target -> target.carrying() != 0).toList();
	}

	/** Returns the free half of a block space that is half full. Equal slabs merge as in the normal game. */
	private static List<PlaceTarget> HalvesIn(Level level, BlockPos pos, Vec3 point, Block placed) {
		BlockState main = PartStorage.MainBlock(level, pos);
		boolean isMerging = main.is(placed) && PartStorage.Cell(level, pos).IsEmpty();
		if (isMerging || !CarriesParts(level, pos, main) || main.getBlock() instanceof StairBlock || main.getBlock() instanceof VerticalSlabBlock) {
			return List.of();
		}

		VoxelShape blocking = BlockingShape(level, pos);
		return Stream.of(Direction.DOWN, Direction.UP)
			.map(support -> PlaceTarget.Of(pos, new Surface(support, 0), point, blocking, Shapes.block()))
			.filter(target -> (target.blocked() & target.surface().Octants(Surface.ALL_QUADRANTS, 1)) == 0)
			.toList();
	}

	/** Whether the rules allow a small block in the space, and whether it needs this mod at all. */
	private static boolean AllowsSharing(Level level, RuleSet rules, BlockPos pos, Surface clicked) {
		BlockState main = PartStorage.MainBlock(level, pos);
		boolean isRow = SmallBlocks.IsRow(main.getBlock());
		boolean isShared = isRow || SmallBlocks.CanShare(main) || !PartStorage.Cell(level, pos).Parts().isEmpty();
		if (isShared && !rules.IsEnabled(Feature.SMALL_BLOCKS) || isRow && !rules.IsEnabled(Feature.FENCE_ROWS)) {
			return false;
		}

		if (CarriesParts(level, pos, main)) {
			return rules.IsEnabled(main.getBlock() instanceof StairBlock ? Feature.STAIR_SEATING : Feature.SLAB_SEATING);
		}

		return isShared || IsOpen(main) && rules.IsEnabled(Feature.SLAB_SEATING) && IsUnusual(level, pos, clicked);
	}

	/** Whether a block at the surface of an empty space cannot be placed the normal way, because only a part of the face is there. */
	private static boolean IsUnusual(Level level, BlockPos pos, Surface clicked) {
		BlockPos behind = pos.relative(clicked.support());
		int covered = clicked.CoveredBy(Spaces.Solid(level, behind));
		return clicked.layer() == 1 || covered != 0 && covered != Surface.ALL_QUADRANTS || !Spaces.IsPlain(level, behind);
	}

	/** Returns the hit location within the block space, moved along the hit face. */
	private static Vec3 LocalPoint(BlockHitResult hit, double nudge) {
		return hit.getLocation().subtract(Vec3.atLowerCornerOf(hit.getBlockPos())).add(hit.getDirection().getUnitVec3().scale(nudge));
	}
}
