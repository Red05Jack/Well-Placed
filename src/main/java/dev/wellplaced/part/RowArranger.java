package dev.wellplaced.part;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** Finds places for blocks next to fences. A fence in the middle moves away from the side where the new block is placed. */
final class RowArranger {
	private static final int MAXIMUM_ROWS = 2;
	private static final int[] STEPS = {0, -RowShape.SHIFT, RowShape.SHIFT};
	/** The new block should be where the player clicked. */
	private static final int WRONG_SIDE_COST = 100;
	private static final int WRONG_LINE_COST = 50;
	private static final int LOST_LINK_COST = 30;
	private static final int MOVE_AGAIN_COST = 20;
	private static final int BEND_COST = 2;
	/** A second row should be able to follow the first one around corners. */
	private static final int BLOCKED_LINE_COST = 8;
	private static final int STEP_COST = 1;

	private RowArranger() {
	}

	/** Adds a small block next to the fence that is the main block, or returns null if there is no space. */
	static PartArranger.@Nullable Result AddSmall(Level level, PartCell cell, Part main, BlockState state, PlaceTarget target) {
		PartArranger.Result best = null;
		double bestCost = Double.POSITIVE_INFINITY;
		for (Vec3i shift : ShiftsOf(main, false)) {
			Part moved = WithBends(level, cell, main.WithShift(shift), target);
			boolean isFree = cell.Parts().stream().allMatch(part -> (part.octants() & moved.octants()) == 0);
			PartArranger.Result result = isFree ? PartArranger.Add(cell.WithMain(moved), null, state, target.WithBlocked(moved.octants())) : null;
			double cost = result == null ? bestCost : MoveCost(main, shift, target) + SideCost(~moved.octants(), target);
			if (cost < bestCost) {
				List<PartArranger.Move> moves = new ArrayList<>(result.moves());
				moves.add(new PartArranger.Move(main, moved));
				best = new PartArranger.Result(result.cell().WithMain(moved), result.added(), moves);
				bestCost = cost;
			}
		}

		return best;
	}

	/** Adds a fence to a block space that is not empty, or returns null if there is no space or if there are already two. */
	static PartArranger.@Nullable Result AddRow(Level level, PartCell cell, BlockState state, PlaceTarget target) {
		if (Rows.At(level, target.pos()).size() >= MAXIMUM_ROWS) {
			return null;
		}

		Part main = Rows.Main(level, target.pos());
		if (main == null) {
			Candidate only = Find(level, cell, null, state, target);
			return only == null ? null : only.result();
		}

		boolean isInCorner = cell.Parts().isEmpty() && target.stack() == null && HasCorner(main.state());
		Candidate best = null;
		for (Vec3i shift : ShiftsOf(main, isInCorner)) {
			Part moved = main.WithShift(shift);
			boolean isFree = cell.Parts().stream().allMatch(part -> (part.octants() & moved.octants()) == 0);
			Candidate candidate = isFree ? Find(level, cell.WithMain(moved), moved, state, target) : null;
			if (candidate != null) {
				candidate = new Candidate(candidate.result(), candidate.cost() + MoveCost(main, shift, target));
				best = best == null || candidate.cost() < best.cost() ? candidate : best;
			}
		}

		if (best == null) {
			return null;
		}

		PartArranger.Result result = cell.Parts().isEmpty() && target.stack() == null ? CleanCorner(level, best.result(), target) : best.result();
		List<PartArranger.Move> moves = new ArrayList<>(result.moves());
		moves.add(new PartArranger.Move(main, result.cell().Main()));
		return new PartArranger.Result(result.cell(), result.added(), moves);
	}

	/** Moves both rows along one axis only, if they do not continue around the corner side by side. */
	private static PartArranger.Result CleanCorner(Level level, PartArranger.Result result, PlaceTarget target) {
		CornerArranger.Pair pair = new CornerArranger.Pair(result.cell().Main(), result.added());
		Vec3i preferred = target.side() == null ? Vec3i.ZERO : target.side().getUnitVec3i();
		CornerArranger.Pair clean = CornerArranger.Arrange(level, target.pos(), pair, preferred);
		return new PartArranger.Result(result.cell().WithMain(clean.first()).WithParts(List.of(clean.second())), clean.second(), result.moves());
	}

	/** Returns the moved main block with the directions in which it leads to neighbors in the middle. */
	private static Part WithBends(Level level, PartCell cell, Part moved, PlaceTarget target) {
		int reserved = cell.Parts().stream().mapToInt(Part::octants).reduce(0, (first, second) -> first | second);
		Part connected = Rows.ConnectAll(level, target.pos(), new Rows.Setting(moved, cell.Parts().stream().filter(Part::IsRow).toList(), reserved));
		return moved.WithLinks(moved.state(), connected.bends());
	}

	/** Finds the best place for the new fence while the main block keeps its place. */
	private static @Nullable Candidate Find(Level level, PartCell cell, @Nullable Part main, BlockState state, PlaceTarget target) {
		int taken = target.blocked() | (main == null ? 0 : main.octants());
		List<Part> rows = new ArrayList<>(cell.Parts().stream().filter(Part::IsRow).toList());
		if (main != null) {
			rows.add(main);
		}

		int reserved = rows.stream().mapToInt(Part::octants).reduce(taken, (first, second) -> first | second);
		Part single = new Part(Octants.ALL, Direction.DOWN, new Vec3i(0, cell.MainShift().getY(), 0), state);
		Candidate best = null;
		boolean isDiagonal = main != null && StepsOf(main.shift()) > 1;
		List<Vec3i> shifts = isDiagonal ? List.of(new Vec3i(-main.shift().getX(), main.shift().getY(), -main.shift().getZ())) : ShiftsOf(single, false);
		for (Vec3i shift : shifts) {
			Part placed = single.WithShift(shift);
			if ((RowShape.PostOctants(shift) & reserved) != 0 || state.getBlock() instanceof FenceGateBlock && (placed.octants() & reserved) != 0) {
				continue;
			}

			Part connected = Rows.ConnectAll(level, target.pos(), new Rows.Setting(placed, rows, reserved));
			Part small = main == null ? PartStorage.MainPart(level, target.pos()) : null;
			PartArranger.Result result = PartArranger.AddFixed(level, cell, small, connected, target.WithBlocked(taken));
			if (result == null) {
				continue;
			}

			double cost = CostOf(level, new Rows.Setting(connected, rows, reserved), main, target);
			best = best == null || cost < best.cost() ? new Candidate(result, cost) : best;
		}

		return best;
	}

	/** Rates the place of a new fence. */
	private static double CostOf(Level level, Rows.Setting setting, @Nullable Part main, PlaceTarget target) {
		Part row = setting.row();
		Part unhindered = Rows.ConnectAll(level, target.pos(), new Rows.Setting(row, setting.rows(), 0));
		int cost = Integer.bitCount(row.bends()) * BEND_COST + StepsOf(row.shift()) * STEP_COST;
		int reach = row.octants();
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			boolean isLost = RowShape.IsConnected(unhindered.state(), direction) && !RowShape.IsConnected(row.state(), direction);
			cost += isLost ? LOST_LINK_COST : 0;
			if (main != null && RowShape.IsConnected(main.state(), direction)) {
				int arm = RowShape.ArmOctants(row.shift(), direction);
				boolean isBlocked = (arm & setting.reserved()) != 0;
				cost += isBlocked ? BLOCKED_LINE_COST : 0;
				reach |= isBlocked ? 0 : arm;
			}
		}

		if (target.stack() != null) {
			Vec3i wanted = target.stack().shift();
			boolean isInLine = wanted.getX() == row.shift().getX() && wanted.getZ() == row.shift().getZ();
			return cost + (isInLine ? 0 : WRONG_LINE_COST);
		}

		return cost + SideCost(reach, target) - Nearness(row.shift(), target);
	}

	/** Returns the cost of moving a fence. Once it has left the middle, it should stay where it is. */
	private static double MoveCost(Part row, Vec3i shift, PlaceTarget target) {
		if (shift.equals(row.shift())) {
			return 0.0;
		}

		return Nearness(shift, target) + (RowShape.IsMoved(row.shift()) ? MOVE_AGAIN_COST : StepsOf(shift) * STEP_COST);
	}

	/** Returns a small positive number if the place is on the clicked side, and a negative one if it is on the other side. */
	private static double Nearness(Vec3i shift, PlaceTarget target) {
		return (shift.getX() * (target.click().x() - 0.5) + shift.getZ() * (target.click().z() - 0.5)) / RowShape.SHIFT;
	}

	/** Checks whether the octants contain the quarter of the block space that was clicked. */
	private static int SideCost(int octants, PlaceTarget target) {
		int quarter = (target.click().x() < 0.5 ? 0 : 1) | (target.click().z() < 0.5 ? 0 : 2);
		return (octants & 0b10001 << quarter) != 0 ? 0 : WRONG_SIDE_COST;
	}

	/** Whether the fence leads around a corner. */
	private static boolean HasCorner(BlockState state) {
		return Direction.Plane.HORIZONTAL.stream()
			.anyMatch(direction -> RowShape.IsConnected(state, direction) && RowShape.IsConnected(state, direction.getClockWise()));
	}

	/** Returns along how many axes the place is away from the middle. */
	private static int StepsOf(Vec3i shift) {
		return (shift.getX() == 0 ? 0 : 1) + (shift.getZ() == 0 ? 0 : 1);
	}

	/**
	 * Returns all places that a fence can have: the middle of the block space and the middle of each half. A gate only moves forwards and
	 * backwards. Diagonal places are only for corners, see {@link CornerArranger}.
	 */
	private static List<Vec3i> ShiftsOf(Part row, boolean isInCorner) {
		boolean isGate = row.state().getBlock() instanceof FenceGateBlock;
		Direction.Axis gateAxis = isGate ? row.state().getValue(FenceGateBlock.FACING).getAxis() : null;
		List<Vec3i> shifts = new ArrayList<>();
		for (int x : STEPS) {
			for (int z : STEPS) {
				boolean isDiagonal = !isInCorner && x != 0 && z != 0 && (x != row.shift().getX() || z != row.shift().getZ());
				boolean isPossible = !isDiagonal && (!isGate || (gateAxis == Direction.Axis.X ? z : x) == 0);
				if (isPossible) {
					shifts.add(new Vec3i(x, row.shift().getY(), z));
				}
			}
		}

		return shifts;
	}

	/** A possible result. The one with the lowest cost wins. */
	private record Candidate(PartArranger.Result result, double cost) {
	}
}
