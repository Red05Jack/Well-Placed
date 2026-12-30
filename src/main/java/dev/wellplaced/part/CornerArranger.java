package dev.wellplaced.part;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * Keeps the corners of two rows clean. Both only move diagonally if they continue around the corner side by side. Otherwise, they move along
 * one axis, so the line that stays in the middle has no jog.
 */
final class CornerArranger {
	private static final int LINK_VALUE = 30;
	private static final int JOG_COST = 2;

	private CornerArranger() {
	}

	/**
	 * Returns the cleanest places of two rows in a block space, which are the given ones if nothing is better.
	 *
	 * @param preferred the direction in which the second row should rather stand
	 */
	static Pair Arrange(Level level, BlockPos pos, Pair pair, Vec3i preferred) {
		// Two steps lead from one side of the corner to the other one.
		return pair.IsOpposite() ? Improve(level, pos, Improve(level, pos, pair, preferred), preferred) : pair;
	}

	/** Returns the best places that differ along one axis at most. */
	private static Pair Improve(Level level, BlockPos pos, Pair pair, Vec3i preferred) {
		Pair best = pair;
		int bestCost = CostOf(level, pos, Connect(level, pos, pair));
		for (Vec3i shift : AlternativesTo(pair.second().shift(), preferred)) {
			Pair moved = Connect(level, pos, pair.MovedTo(shift));
			int cost = CostOf(level, pos, moved);
			if (cost < bestCost && KeepsLinks(pair.first(), moved.first())) {
				best = moved;
				bestCost = cost;
			}
		}

		return best;
	}

	/** Arranges the corners next to a changed block space again. */
	static void ArrangeAround(ServerLevel level, BlockPos pos) {
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			BlockPos corner = pos.relative(direction);
			if (ArrangeAt(level, corner)) {
				Rows.RefreshAround(level, corner);
			}
		}
	}

	/** Arranges the two rows in the block space again. Returns whether something changed. */
	private static boolean ArrangeAt(ServerLevel level, BlockPos pos) {
		PartCell cell = PartStorage.Cell(level, pos);
		Part main = Rows.Main(level, pos);
		if (main == null || cell.Parts().size() != 1 || !cell.Parts().getFirst().IsRow()) {
			return false;
		}

		Pair pair = new Pair(main, cell.Parts().getFirst());
		Pair arranged = Arrange(level, pos, pair, Vec3i.ZERO);
		if (arranged == pair) {
			return false;
		}

		List<PartArranger.Move> moves = List.of(
			new PartArranger.Move(pair.first(), arranged.first()), new PartArranger.Move(pair.second(), arranged.second())
		);
		Map<BlockPos, PartCell> followers = Stacks.Follow(level, pos, moves);
		if (followers == null) {
			return false;
		}

		followers.forEach((next, changed) -> PartStorage.SetCell(level, next, changed));
		Rows.Store(level, pos, pair.second(), arranged.second());
		Rows.Store(level, pos, pair.first(), arranged.first());
		return true;
	}

	/** Returns the places that differ along one axis: a diagonal place loses an axis, and a straight one gets another one. */
	private static List<Vec3i> AlternativesTo(Vec3i shift, Vec3i preferred) {
		int x = shift.getX();
		int y = shift.getY();
		int z = shift.getZ();
		List<Vec3i> result = new ArrayList<>();
		if (x != 0 && z != 0) {
			result.add(new Vec3i(x, y, 0));
			result.add(new Vec3i(0, y, z));
		} else {
			for (int step : new int[] {-RowShape.SHIFT, RowShape.SHIFT}) {
				result.add(x == 0 ? new Vec3i(step, y, z) : new Vec3i(x, y, step));
			}
		}

		result.sort(Comparator.comparingInt(place -> -(place.getX() * preferred.getX() + place.getZ() * preferred.getZ())));
		return result;
	}

	/** Connects both rows with their neighbors. The first one has priority. */
	private static Pair Connect(Level level, BlockPos pos, Pair pair) {
		Part first = Rows.ConnectAll(level, pos, new Rows.Setting(pair.first(), List.of(pair.second()), RowShape.PostOctants(pair.second().shift())));
		Part second = Rows.ConnectAll(level, pos, new Rows.Setting(pair.second(), List.of(first), first.octants()));
		return new Pair(first, second);
	}

	/** Rates the connections. Two rows that lead into the same one only count once. */
	private static int CostOf(Level level, BlockPos pos, Pair pair) {
		int cost = 0;
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			List<Part> neighbors = Rows.At(level, pos.relative(direction));
			int links = 0;
			for (Part row : List.of(pair.first(), pair.second())) {
				if (RowShape.IsConnected(row.state(), direction)) {
					links++;
					cost += HasJog(row, direction, neighbors) ? JOG_COST : 0;
				}
			}

			cost -= (neighbors.size() == 1 ? Math.min(links, 1) : links) * LINK_VALUE;
		}

		return cost;
	}

	/** Whether the row does not meet its neighbor in a straight line. */
	private static boolean HasJog(Part row, Direction direction, List<Part> neighbors) {
		Direction.Axis across = RowShape.Across(direction);
		return !neighbors.isEmpty() && neighbors.stream().noneMatch(neighbor -> neighbor.shift().get(across) == row.shift().get(across));
	}

	/** Whether the moved row still has all connections. */
	private static boolean KeepsLinks(Part row, Part moved) {
		return Direction.Plane.HORIZONTAL.stream()
			.allMatch(direction -> !RowShape.IsConnected(row.state(), direction) || RowShape.IsConnected(moved.state(), direction));
	}

	/** Two rows in one block space. */
	record Pair(Part first, Part second) {
		/** Whether the rows are fences on opposite sides of the middle. */
		private boolean IsOpposite() {
			boolean hasGate = this.first.state().getBlock() instanceof FenceGateBlock || this.second.state().getBlock() instanceof FenceGateBlock;
			return !hasGate && RowShape.IsMoved(this.second.shift())
				&& this.first.shift().getX() == -this.second.shift().getX() && this.first.shift().getZ() == -this.second.shift().getZ();
		}

		/** Returns a copy with the second row at another place and the first one on the opposite side. */
		private Pair MovedTo(Vec3i shift) {
			return new Pair(this.first.WithShift(new Vec3i(-shift.getX(), this.first.shift().getY(), -shift.getZ())), this.second.WithShift(shift));
		}
	}
}
