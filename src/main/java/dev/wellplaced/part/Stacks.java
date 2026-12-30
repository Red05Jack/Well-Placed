package dev.wellplaced.part;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** Keeps small blocks in line that stand on each other or hang from each other in neighboring block spaces. */
public final class Stacks {
	/** Protects against endless work. No stack is longer than the world is high. */
	private static final int MAXIMUM_STEPS = 8192;

	private Stacks() {
	}

	/**
	 * Returns the state that must be shown instead of the block that carries the part, so the vanilla check for the support is right. Null
	 * means that the real block is right.
	 */
	public static @Nullable BlockState SupportView(Level level, BlockPos pos, Part part) {
		if (!SmallBlocks.CanShare(part.state())) {
			return Seat.SupportView(level, pos, part);
		}

		if (Surface.Of(part).layer() == 1) {
			// The main block carries the part, but vanilla looks at the next block space. Of a slab or stair, only the shape counts.
			BlockState main = PartStorage.MainBlock(level, pos);
			int carrying = new Surface(part.support(), 0).QuadrantsOf(Octants.Filled(PartSlots.BlockingShape(level, pos)));
			if ((Surface.Of(part).QuadrantsOf(part.octants()) & ~carrying) != 0) {
				return CarrierBelow(level, pos, part);
			}

			return Block.isShapeFullBlock(SmallBlocks.Outline(main)) ? main : Blocks.STONE.defaultBlockState();
		}

		BlockPos supportPos = pos.relative(part.support());
		List<Part> rows = Rows.At(level, supportPos);
		if (!rows.isEmpty() && !PartStorage.Cell(level, supportPos).IsEmpty()) {
			BlockState carrier = CarrierBelow(level, pos, part);
			if (!carrier.isAir() || !PartSlots.IsHalf(PartStorage.MainBlock(level, supportPos))) {
				return carrier;
			}
		}

		if (!SmallBlocks.CanShare(PartStorage.MainBlock(level, supportPos))) {
			return LargeSupportView(level, supportPos, part);
		}

		boolean isNormal = part.shift().equals(Vec3i.ZERO) && PartStorage.Cell(level, supportPos).IsEmpty();
		if (isNormal || !SmallBlocks.CanShare(PartStorage.MainBlock(level, supportPos))) {
			return null;
		}

		return CarrierBelow(level, pos, part);
	}

	/** Whether the part stands at the border of its block space, or on a block that reaches out of the next one. */
	public static boolean IsAtBorder(Level level, BlockPos pos, Part part) {
		return Surface.Of(part).layer() == 0 || !CarrierBelow(level, pos, part).isAir();
	}

	/** Returns the fence or small block in the next block space that is exactly in line with the part, or air. */
	private static BlockState CarrierBelow(Level level, BlockPos pos, Part part) {
		BlockPos supportPos = pos.relative(part.support());
		Direction face = part.support().getOpposite();
		return Stream.concat(Rows.At(level, supportPos).stream(), PartStorage.Items(level, supportPos).stream())
			.filter(carrier -> carrier.EndsAt(face) && carrier.shift().equals(part.shift()))
			.findFirst().map(Part::state).orElse(Blocks.AIR.defaultBlockState());
	}

	/** Checks which part of the face of a large block is really there. */
	private static @Nullable BlockState LargeSupportView(Level level, BlockPos supportPos, Part part) {
		boolean isNormal = part.shift().equals(Vec3i.ZERO) && Spaces.IsPlain(level, supportPos);
		BlockState support = PartStorage.MainBlock(level, supportPos);
		if (isNormal) {
			return null;
		}

		Surface surface = new Surface(part.support(), 0);
		int covered = surface.CoveredBy(Spaces.Solid(level, supportPos));
		int needed = part.octants() == 0 ? Surface.ALL_QUADRANTS : surface.QuadrantsOf(part.octants());
		if ((needed & ~covered) != 0) {
			return part.octants() == 0 ? null : Blocks.AIR.defaultBlockState();
		}

		return support.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, part.support().getOpposite()) ? null : Blocks.STONE.defaultBlockState();
	}

	/** Asks the block how it reacts to a changed neighbor. If another block carries it than vanilla expects, that one is shown. */
	public static BlockState UpdateShape(ServerLevel level, BlockPos pos, Part part, Direction direction, BlockState neighbor) {
		BlockPos supportPos = pos.relative(part.support());
		BlockState carrier = SupportView(level, pos, part);
		if (carrier == null) {
			return part.state().updateShape(level, level, pos, direction, pos.relative(direction), neighbor, level.getRandom());
		}

		BlockState shown = direction == part.support() ? carrier : neighbor;
		return PartFocus.Pretend(level, supportPos, carrier, () ->
			part.state().updateShape(level, level, pos, direction, pos.relative(direction), shown, level.getRandom())
		);
	}

	/** Moves everything that is stacked on the moved blocks. Returns the changed cells, or null if something has no space. */
	public static @Nullable Map<BlockPos, PartCell> Follow(Level level, BlockPos start, List<PartArranger.Move> moves) {
		Map<BlockPos, PartCell> changes = new LinkedHashMap<>();
		Deque<Step> steps = new ArrayDeque<>();
		moves.forEach(move -> steps.add(new Step(start, move)));
		for (int count = 0; !steps.isEmpty(); count++) {
			Step step = steps.remove();
			if (count > MAXIMUM_STEPS) {
				return null;
			}

			if (step.move().from().shift().equals(step.move().to().shift())) {
				continue;
			}

			for (Direction direction : Direction.values()) {
				if (step.move().from().EndsAt(direction) && !FollowInto(level, step, direction, changes, steps)) {
					return null;
				}
			}
		}

		return changes;
	}

	/** Moves the blocks in the next block space that are attached to the moved block. Returns false if there is no space. */
	private static boolean FollowInto(Level level, Step step, Direction direction, Map<BlockPos, PartCell> changes, Deque<Step> steps) {
		BlockPos next = step.pos().relative(direction);
		PartCell cell = changes.getOrDefault(next, PartStorage.Cell(level, next));
		Part main = PartStorage.MainPart(level, next, cell);
		List<Part> items = new ArrayList<>(cell.Parts());
		if (main != null) {
			items.addFirst(main);
		}

		for (Part item : items) {
			boolean isAttached = item.support() == direction.getOpposite() || item.Spans(direction.getAxis());
			if (isAttached && item.shift().equals(step.move().from().shift())) {
				boolean isMain = item == main;
				PartCell others = cell.Filter(part -> part != item);
				Part row = Rows.Main(level, next);
				PlaceTarget target = PlaceTarget.On(
					next, direction.getOpposite(), item.Bounds().getCenter(), PartSlots.BlockingShape(level, next), step.move().to()
				).WithBlocked(row == null ? 0 : row.octants());
				PartArranger.Result result = PartArranger.Add(others, isMain ? null : main, item.state(), target);
				if (result == null) {
					return false;
				}

				Part moved = result.added();
				changes.put(next.immutable(), isMain ? result.cell().Filter(part -> part != moved).WithMain(moved) : result.cell());
				steps.add(new Step(next, new PartArranger.Move(item, moved)));
				result.moves().forEach(move -> steps.add(new Step(next, move)));
				return true;
			}
		}

		return true;
	}

	/** A moved block whose stack still has to follow. */
	private record Step(BlockPos pos, PartArranger.Move move) {
	}
}
