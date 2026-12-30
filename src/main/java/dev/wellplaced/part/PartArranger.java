package dev.wellplaced.part;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import org.jspecify.annotations.Nullable;

/**
 * Finds the place of a new part and moves the parts on the same surface out of its way. It tries every distribution of the parts and
 * takes the best one. There are at most four parts, so this is cheap. All positions are whole sixteenths of a block.
 */
public final class PartArranger {
	private static final int ALL_QUADRANTS = 0b1111;
	/** Quadrant masks for parts that need two quadrants: both along u first, then both along v. */
	private static final int[] PAIRS = {0b0011, 0b1100, 0b0101, 0b1010};
	private static final int[] SINGLES = {0b0001, 0b0010, 0b0100, 0b1000};
	private static final double MIDDLE = 8.0;
	private static final double QUADRANT_CENTER = 4.0;
	/** Two staggered parts stand closer together than two in the middle of their quadrants. */
	private static final double STAGGERED_CENTER = 5.0;
	private static final double CLASH_WEIGHT = 1.0E6;
	/** The clicked location is more important than leaving the other parts where they are. */
	private static final double CLICK_WEIGHT = 4.0;
	/** The gap that small blocks keep if there is enough space. */
	private static final double GAP = 1.0 / 16.0;
	/** A block should also not touch the ones in the next block space, but this matters less. */
	private static final double BORDER_COST = 1.0E-7;
	private static final int OFFSETS = 9;
	/** Of equally good places, the one whose quadrant was clicked wins. */
	private static final double TIE_WEIGHT = 1.0E-4;

	private final Surface m_surface;
	private final PlaceTarget m_target;
	private final List<Item> m_items = new ArrayList<>();
	private final List<Part> m_fixed;
	private final int m_reserved;
	private final int m_region;
	private final List<AABB> m_obstacles;
	/** Blocks next to the surface that the items should not touch. */
	private final List<AABB> m_neighbors;

	private final int[] m_quadrants;
	private double m_bestScore = Double.POSITIVE_INFINITY;
	private Spot @Nullable [] m_best;
	private int[] m_bestQuadrants = {};

	/** Prepares the search for a place of the new block. */
	private PartArranger(PartCell cell, @Nullable Part main, BlockState state, PlaceTarget target) {
		this.m_surface = target.surface();
		this.m_target = target;
		List<Part> present = WithMain(cell, main);
		for (Part part : present) {
			if (IsOnSurface(part, this.m_surface)) {
				this.m_items.add(new Item(part, part.state(), this.m_surface, part.IsTurned()));
			}
		}

		this.m_fixed = present.stream().filter(part -> !IsOnSurface(part, this.m_surface)).toList();
		this.m_reserved = this.m_fixed.stream().mapToInt(Part::octants).reduce(target.blocked(), (first, second) -> first | second);
		this.m_region = target.carrying() & ~this.m_surface.QuadrantsOf(this.m_reserved);
		this.m_items.add(this.IsAcross(state) ? this.TurnLengthwise(state) : new Item(null, this.TurnParallel(state), this.m_surface, false));
		this.m_obstacles = Stream.concat(
			this.m_fixed.stream().map(Part::Bounds),
			Stream.iterate(0, octant -> octant < Octants.COUNT, octant -> octant + 1).filter(octant -> (target.blocked() & 1 << octant) != 0).map(Octants::Box)
		).toList();
		Stream<AABB> row = cell.Main() != null && cell.Main().IsRow() ? cell.Main().Outline().toAabbs().stream() : Stream.empty();
		this.m_neighbors = Stream.concat(this.m_fixed.stream().flatMap(part -> part.Outline().toAabbs().stream()), row).toList();
		this.m_quadrants = new int[this.m_items.size()];
	}

	/** Adds the block to the cell, or returns null if there is no space for it. */
	public static @Nullable Result Add(PartCell cell, BlockState state, PlaceTarget target) {
		return Add(cell, null, state, target);
	}

	/**
	 * Adds the block to the cell, or returns null if there is no space for it.
	 *
	 * @param main the main block, if it is small and gives way like a part
	 */
	public static @Nullable Result Add(PartCell cell, @Nullable Part main, BlockState state, PlaceTarget target) {
		if (SmallBlocks.Slots(state) == 0) {
			return null;
		}

		Result best = null;
		double bestScore = Double.POSITIVE_INFINITY;
		for (Part candidate : MainCandidates(cell, main, target)) {
			PartArranger arranger = new PartArranger(cell, candidate, state, target);
			Result result = target.stack() == null ? arranger.Solve(cell, main, candidate) : arranger.Stack(cell, main, candidate, state);
			if (result != null && (best == null || arranger.m_bestScore < bestScore)) {
				best = result;
				bestScore = arranger.m_bestScore;
			}
		}

		return best;
	}

	/** Adds a block whose place is already decided, or returns null if the other blocks cannot make room for it. */
	public static @Nullable Result AddFixed(Level level, PartCell cell, @Nullable Part main, Part added, PlaceTarget target) {
		PlaceTarget rest = new PlaceTarget(
			target.pos(), target.surface(), target.click(), target.blocked() | added.octants(), 0, new PlaceTarget.Stack(0, Vec3i.ZERO), null
		);
		for (Part candidate : MainCandidates(cell, main, rest)) {
			List<Part> present = WithMain(cell, candidate);
			if (present.stream().allMatch(part -> (part.octants() & rest.blocked()) == 0)) {
				return Result.Of(cell, main, present, present.stream().map(part -> MoveAside(part, added)).toList(), added);
			}
		}

		return MakeRoom(level, cell, main, added, rest);
	}

	/** Arranges the blocks on one surface again, so all of them fit next to the added one. */
	private static @Nullable Result MakeRoom(Level level, PartCell cell, @Nullable Part main, Part added, PlaceTarget target) {
		for (Part part : cell.Parts()) {
			BlockPos behind = target.pos().relative(part.support());
			PlaceTarget again = PlaceTarget.Of(target.pos(), Surface.Of(part), part.Bounds().getCenter(), Shapes.empty(), Spaces.Solid(level, behind))
				.WithBlocked(target.blocked());
			Result result = part.IsRow() ? null : Add(cell.Filter(other -> other != part), main, part.state(), again);
			boolean isRoom = result != null && result.cell().Parts().stream().allMatch(other -> (other.octants() & added.octants()) == 0);
			if (isRoom) {
				List<Part> parts = new ArrayList<>(result.cell().Parts());
				parts.add(added);
				List<Move> moves = new ArrayList<>(result.moves());
				moves.add(new Move(part, result.added()));
				return new Result(result.cell().WithParts(parts), added, moves);
			}
		}

		return null;
	}

	/** Returns the places that the main block can have. Without a fixed place, it can use any free quadrant, far away from the click first. */
	private static List<@Nullable Part> MainCandidates(PartCell cell, @Nullable Part main, PlaceTarget target) {
		boolean isDecided = main == null || main.octants() != 0 || target.stack() == null && IsOnSurface(main, target.surface());
		if (isDecided) {
			return Collections.singletonList(main);
		}

		Surface surface = Surface.Of(main);
		int reserved = cell.Parts().stream().mapToInt(Part::octants).reduce(target.blocked(), (first, second) -> first | second);
		int depth = SmallBlocks.Depth(main.state(), main.support());
		Spot click = new Spot(target.click().get(surface.UAxis()) * 16.0, target.click().get(surface.VAxis()) * 16.0);
		return Arrays.stream(SmallBlocks.Slots(main.state()) == 1 ? SINGLES : PAIRS).boxed()
			.sorted(Comparator.comparingDouble(mask -> -CenterOf(mask, QUADRANT_CENTER).DistanceSquared(click)))
			.map(mask -> new Part(surface.Octants(mask, depth), main.support(), main.shift(), main.state()))
			.filter(part -> (part.octants() & reserved) == 0)
			.collect(Collectors.toList());
	}

	/** Returns the main block, if there is a small one, and all parts. */
	private static List<Part> WithMain(PartCell cell, @Nullable Part main) {
		return main == null ? cell.Parts() : Stream.concat(Stream.of(main), cell.Parts().stream()).toList();
	}

	/** A part that reaches from the floor to the ceiling belongs to both surfaces. */
	private static boolean IsOnSurface(Part part, Surface surface) {
		return Surface.Of(part).equals(surface)
			|| surface.layer() == 0 && part.support() == surface.support().getOpposite() && part.Spans(surface.support().getAxis());
	}

	/** Puts the block exactly in line with the block that carries it. */
	private @Nullable Result Stack(PartCell cell, @Nullable Part main, @Nullable Part candidate, BlockState state) {
		int depth = SmallBlocks.Depth(state, this.m_surface.support());
		List<Part> present = WithMain(cell, candidate);
		int occupied = present.stream().mapToInt(Part::octants).reduce(this.m_target.blocked(), (first, second) -> first | second);
		int quadrants = this.m_target.stack().quadrants();
		Vec3i place = this.m_target.stack().shift();
		for (int mask : SmallBlocks.Slots(state) == 1 ? SINGLES : PAIRS) {
			int octants = this.m_surface.Octants(mask, depth);
			boolean isInLine = quadrants == 0 || (mask & ~quadrants) == 0;
			if (isInLine && (octants & occupied) == 0) {
				int height = place.get(this.m_surface.support().getAxis());
				Vec3i shift = Math.abs(height) == Seat.HALF ? place : place.relative(this.m_surface.support().getAxis(), -height);
				Part added = new Part(octants, this.m_surface.support(), shift, state);
				return Result.Of(cell, main, present, present.stream().map(part -> MoveAside(part, added)).toList(), added);
			}
		}

		return null;
	}

	/** Finds the best places for all blocks on the surface. */
	private @Nullable Result Solve(PartCell cell, @Nullable Part main, @Nullable Part candidate) {
		if (Integer.bitCount(this.m_region) < this.m_items.stream().mapToInt(item -> item.m_slots).sum()) {
			return null;
		}

		this.Distribute(0, 0);
		return this.m_best == null ? null : this.Finish(cell, main, candidate, this.m_best);
	}

	/** Whether the block is a lever that would lie across a surface that is only half a block wide, for example the step of a stair. */
	private boolean IsAcross(BlockState state) {
		boolean isAlongU = this.m_region == PAIRS[0] || this.m_region == PAIRS[1];
		boolean isAlongV = this.m_region == PAIRS[2] || this.m_region == PAIRS[3];
		if (!(state.getBlock() instanceof LeverBlock) || !isAlongU && !isAlongV) {
			return false;
		}

		Item item = new Item(null, state, this.m_surface, false);
		return isAlongU != item.m_sizeU > item.m_sizeV;
	}

	/** Turns a lever by 90 degrees. The game only knows upright levers on walls, so those are turned by this mod. */
	private Item TurnLengthwise(BlockState state) {
		if (this.m_surface.support().getAxis().isHorizontal()) {
			return new Item(null, state, this.m_surface, true);
		}

		return new Item(null, state.setValue(LeverBlock.FACING, state.getValue(LeverBlock.FACING).getClockWise()), this.m_surface, false);
	}

	/** Turns a lever like the one that is already on the surface, so both can stand side by side. */
	private BlockState TurnParallel(BlockState state) {
		if (!(state.getBlock() instanceof LeverBlock)) {
			return state;
		}

		Direction facing = state.getValue(LeverBlock.FACING);
		return this.m_items.stream().filter(Item::IsLever).map(item -> item.m_state.getValue(LeverBlock.FACING))
			.filter(other -> other.getAxis() != facing.getAxis()).findFirst().map(other -> state.setValue(LeverBlock.FACING, other)).orElse(state);
	}

	/** Whether two levers would stand in a line along their long sides. */
	private boolean HasLeversInLine() {
		if (this.m_items.stream().filter(Item::IsLever).count() < 2) {
			return false;
		}

		for (int index = 0; index < this.m_items.size(); index++) {
			Item item = this.m_items.get(index);
			boolean isAlongU = this.m_quadrants[index] == 0b0011 || this.m_quadrants[index] == 0b1100;
			if (item.IsLever() && isAlongU != item.m_sizeU > item.m_sizeV) {
				return true;
			}
		}

		return false;
	}

	/** Gives every item its own quadrants. */
	private void Distribute(int index, int used) {
		if (index == this.m_items.size()) {
			if (!this.HasLeversInLine()) {
				this.Locate(used);
			}

			return;
		}

		Item item = this.m_items.get(index);
		for (int mask : item.m_slots == 1 ? SINGLES : PAIRS) {
			boolean isFree = (mask & (used | ~this.m_region)) == 0 && (this.m_surface.Octants(mask, item.m_depth) & this.m_reserved) == 0;
			if (isFree) {
				this.m_quadrants[index] = mask;
				this.Distribute(index + 1, used | mask);
			}
		}
	}

	/** Finds the locations for the current distribution. */
	private void Locate(int used) {
		boolean isWholeSurface = this.m_region == ALL_QUADRANTS;
		if (isWholeSurface && this.m_items.size() == 1) {
			this.Rate(new Spot[] {new Spot(MIDDLE, MIDDLE)});
		} else if (isWholeSurface && this.m_items.size() == 2 && Integer.bitCount(used) == 2) {
			if (used == 0b1001 || used == 0b0110) {
				Spot[] near = Arrays.stream(this.m_quadrants).mapToObj(mask -> CenterOf(mask, STAGGERED_CENTER)).toArray(Spot[]::new);
				Spot[] far = Arrays.stream(this.m_quadrants).mapToObj(mask -> CenterOf(mask, QUADRANT_CENTER)).toArray(Spot[]::new);
				this.Rate(this.Closeness(near, List.of()) > 0.0 ? far : near);
			}
		} else {
			this.SpreadOut(this.m_quadrants.clone(), this.m_region & ~used);
		}
	}

	/** Lets items next to a free quadrant move halfway into it. If several items can do so, all choices are rated. */
	private void SpreadOut(int[] areas, int free) {
		if (free == 0) {
			this.Rate(Arrays.stream(areas).mapToObj(mask -> CenterOf(mask, QUADRANT_CENTER)).toArray(Spot[]::new));
			return;
		}

		int quadrant = Integer.lowestOneBit(free);
		boolean isUsed = false;
		for (int index = 0; index < areas.length; index++) {
			int area = areas[index] | quadrant;
			if (Integer.bitCount(areas[index]) == 1 && Arrays.stream(PAIRS).anyMatch(pair -> pair == area)) {
				int[] wider = areas.clone();
				wider[index] = area;
				this.SpreadOut(wider, free & ~quadrant);
				isUsed = true;
			}
		}

		if (!isUsed) {
			this.SpreadOut(areas, free & ~quadrant);
		}
	}

	/** Returns the middle of the quadrants. */
	private static Spot CenterOf(int mask, double quadrantCenter) {
		double u = 0.0;
		double v = 0.0;
		for (int quadrant = 0; quadrant < Surface.QUADRANTS; quadrant++) {
			if ((mask & 1 << quadrant) != 0) {
				u += (quadrant & 1) == 0 ? quadrantCenter : 16.0 - quadrantCenter;
				v += (quadrant & 2) == 0 ? quadrantCenter : 16.0 - quadrantCenter;
			}
		}

		int count = Integer.bitCount(mask);
		return new Spot(u / count, v / count);
	}

	/** Moves the spots inside the region and remembers them if they are better than the best ones so far. */
	private void Rate(Spot[] spots) {
		Spot[] placed = new Spot[spots.length];
		double score = 0.0;
		for (int index = 0; index < spots.length; index++) {
			Item item = this.m_items.get(index);
			placed[index] = this.KeepInside(item, spots[index]);
			Spot wanted = item.m_part == null
				? new Spot(this.m_target.click().get(this.m_surface.UAxis()) * 16.0, this.m_target.click().get(this.m_surface.VAxis()) * 16.0)
				: item.m_current;
			score += placed[index].DistanceSquared(wanted) * (item.m_part == null ? CLICK_WEIGHT : 1.0);
			if (item.m_part == null) {
				score += CenterOf(this.m_quadrants[index], QUADRANT_CENTER).DistanceSquared(wanted) * TIE_WEIGHT;
			}
		}

		// Blocks on other surfaces can still give way, so they do not decide which quadrants are used.
		score += (this.Clash(placed) + this.Closeness(placed, List.of())) * CLASH_WEIGHT;
		if (score < this.m_bestScore) {
			this.m_bestScore = score;
			this.m_best = placed;
			this.m_bestQuadrants = this.m_quadrants.clone();
		}
	}

	/** Moves an item away from the border of the region, unless it is wider than the region. */
	private Spot KeepInside(Item item, Spot spot) {
		return new Spot(KeepInside(spot.u, item.m_sizeU, 0b0101, 0b1010), KeepInside(spot.v, item.m_sizeV, 0b0011, 0b1100));
	}

	/** Returns the center moved so far that the block stays inside its quadrants. */
	private double KeepInside(double center, double size, int lowerHalf, int upperHalf) {
		double min = ((this.m_region & lowerHalf) != 0 ? 0.0 : MIDDLE) + size / 2.0;
		double max = ((this.m_region & upperHalf) != 0 ? 16.0 : MIDDLE) - size / 2.0;
		return min <= max ? Math.clamp(center, min, max) : center;
	}

	/** The total volume in which hitboxes overlap each other, the main block, or the neighbor blocks. */
	private double Clash(Spot[] spots) {
		List<AABB> boxes = new ArrayList<>();
		for (int index = 0; index < spots.length; index++) {
			boxes.add(this.m_items.get(index).BoundsAt(spots[index]));
		}

		double volume = 0.0;
		for (int index = 0; index < boxes.size(); index++) {
			AABB box = boxes.get(index);
			volume += Math.max(0.0, Volume(box) - Overlap(box, new AABB(BlockPos.ZERO)));
			for (AABB obstacle : this.m_obstacles) {
				volume += Overlap(box, obstacle);
			}

			for (AABB other : boxes.subList(index + 1, boxes.size())) {
				volume += Overlap(box, other);
			}
		}

		// Ignores rounding errors.
		return Math.round(volume * 1.0E9) / 1.0E9;
	}

	/** Measures how far the items reach into the gap around each other and around the neighbors. */
	private double Closeness(Spot[] spots, List<AABB> neighbors) {
		double volume = 0.0;
		for (int index = 0; index < spots.length; index++) {
			AABB wide = this.m_items.get(index).BoundsAt(spots[index]).inflate(GAP);
			for (AABB neighbor : neighbors) {
				volume += Overlap(wide, neighbor);
			}

			for (int other = index + 1; other < spots.length; other++) {
				volume += Overlap(wide, this.m_items.get(other).BoundsAt(spots[other]));
			}
		}

		return Math.round(volume * 1.0E9) / 1.0E9;
	}

	/** Returns the volume of the box. */
	private static double Volume(AABB box) {
		return box.getXsize() * box.getYsize() * box.getZsize();
	}

	/** Returns the volume that both boxes share. */
	private static double Overlap(AABB first, AABB second) {
		return first.intersects(second) ? Volume(first.intersect(second)) : 0.0;
	}

	/** Turns the best locations into parts. */
	private Result Finish(PartCell cell, @Nullable Part main, @Nullable Part candidate, Spot[] spots) {
		if (spots.length > 1 || !this.m_neighbors.isEmpty()) {
			this.AddIrregularities(spots);
		}

		List<Part> arranged = new ArrayList<>();
		for (int index = 0; index < spots.length; index++) {
			Item item = this.m_items.get(index);
			int octants = this.m_surface.Octants(this.m_bestQuadrants[index], item.m_depth);
			arranged.add(new Part(octants, this.m_surface.support(), item.ShiftTo(spots[index]), item.m_state, item.m_isTurned ? Part.TURNED : 0));
		}

		Part added = arranged.getLast();
		List<Part> present = WithMain(cell, candidate);
		Iterator<Part> next = arranged.iterator();
		List<Part> placed = present.stream().map(part -> IsOnSurface(part, this.m_surface) ? next.next() : MoveAside(part, added)).toList();
		return Result.Of(cell, main, present, placed, added);
	}

	/**
	 * Moves small parts by up to one sixteenth, but keeps a gap between them. The position in the world decides, so the result is always the
	 * same. A single part only moves if it would touch something.
	 */
	private void AddIrregularities(Spot[] spots) {
		for (int index = 0; index < spots.length; index++) {
			Item item = this.m_items.get(index);
			if (item.m_slots == 1) {
				BlockPos pos = this.m_target.pos();
				long seed = Mth.getSeed(pos.getX() * 4 + this.m_bestQuadrants[index], pos.getY(), pos.getZ());
				int first = spots.length == 1 ? OFFSETS / 2 : Math.floorMod(seed >> 8, OFFSETS);
				spots[index] = this.BestSpotNear(spots, index, first);
			}
		}
	}

	/** Returns the spot at most one sixteenth away that has the most space. Of equally good ones, the first in the given order wins. */
	private Spot BestSpotNear(Spot[] spots, int index, int first) {
		Item item = this.m_items.get(index);
		Spot regular = spots[index];
		Spot best = regular;
		double bestCost = Double.POSITIVE_INFINITY;
		Spot[] moved = spots.clone();
		for (int step = 0; step < OFFSETS; step++) {
			int offset = (first + step) % OFFSETS;
			moved[index] = this.KeepInside(item, new Spot(regular.u + offset % 3 - 1, regular.v + offset / 3 - 1));
			boolean isAtBorder = moved[index].u + item.m_sizeU / 2.0 > 15.0 || moved[index].v + item.m_sizeV / 2.0 > 15.0;
			double cost = this.Clash(moved) + this.Closeness(moved, this.m_neighbors) + (isAtBorder ? BORDER_COST : 0.0);
			if (cost < bestCost) {
				best = moved[index];
				bestCost = cost;
			}
		}

		return best;
	}

	/** A part on another surface keeps its octants, but gives way if it stands in the space that is now used or touches the added part. */
	private static Part MoveAside(Part part, Part added) {
		if (!IsNear(part, added, GAP)) {
			return part;
		}

		Surface surface = Surface.Of(part);
		Item item = new Item(part, part.state(), surface, part.IsTurned());
		Part moved = part.WithShift(item.ShiftTo(CenterOf(surface.QuadrantsOf(part.octants()), QUADRANT_CENTER)));
		return IsNear(part, added, 0.0) || !IsNear(moved, added, GAP) ? moved : part;
	}

	/** Whether the distance between the parts is smaller than the gap. */
	private static boolean IsNear(Part part, Part added, double gap) {
		return part.Bounds().inflate(gap - 1.0E-6).intersects(added.Bounds());
	}

	/**
	 * @param cell the cell with the new part
	 * @param added the new part
	 * @param moves the old and new places of all blocks that were already there
	 */
	public record Result(PartCell cell, Part added, List<Move> moves) {
		/** Combines the placed blocks. The lists contain the main block first, if it is small, and then all parts. */
		private static Result Of(PartCell cell, @Nullable Part main, List<Part> present, List<Part> placed, Part added) {
			List<Move> moves = new ArrayList<>();
			for (int index = 0; index < present.size(); index++) {
				moves.add(new Move(index == 0 && main != null ? main : present.get(index), placed.get(index)));
			}

			List<Part> parts = new ArrayList<>(main == null ? placed : placed.subList(1, placed.size()));
			parts.add(added);
			PartCell changed = cell.WithParts(parts);
			return new Result(main == null ? changed : changed.WithMain(placed.getFirst()), added, moves);
		}
	}

	/** The old and the new place of a block. */
	public record Move(Part from, Part to) {
	}

	/** A location on the surface in sixteenths of a block. */
	private record Spot(double u, double v) {
		/** Returns the square of the distance to another spot. */
		double DistanceSquared(Spot other) {
			return Mth.square(this.u - other.u) + Mth.square(this.v - other.v);
		}
	}

	/** A part on the surface or, without a part, the new block. */
	private static final class Item {
		private final @Nullable Part m_part;
		private final BlockState m_state;
		private final boolean m_isTurned;
		private final Surface m_surface;
		private final int m_slots;
		private final int m_depth;
		private final AABB m_bounds;
		private final Spot m_center;
		private final Spot m_current;
		private final double m_sizeU;
		private final double m_sizeV;

		/** Creates an item from an existing part, or from a new block if there is no part. */
		private Item(@Nullable Part part, BlockState state, Surface surface, boolean isTurned) {
			this.m_part = part;
			this.m_state = state;
			this.m_isTurned = isTurned;
			this.m_surface = surface;
			this.m_slots = SmallBlocks.Slots(state) == 2 ? 2 : 1;
			this.m_depth = SmallBlocks.Depth(state, surface.support());
			this.m_bounds = SmallBlocks.Outline(state, isTurned).bounds();
			Direction.Axis u = surface.UAxis();
			Direction.Axis v = surface.VAxis();
			this.m_center = new Spot((this.m_bounds.min(u) + this.m_bounds.max(u)) * MIDDLE, (this.m_bounds.min(v) + this.m_bounds.max(v)) * MIDDLE);
			this.m_current = part == null ? this.m_center : new Spot(this.m_center.u + part.shift().get(u), this.m_center.v + part.shift().get(v));
			this.m_sizeU = (this.m_bounds.max(u) - this.m_bounds.min(u)) * 16.0;
			this.m_sizeV = (this.m_bounds.max(v) - this.m_bounds.min(v)) * 16.0;
		}

		/** Whether the block is a lever, whose base is longer than wide. */
		private boolean IsLever() {
			return this.m_state.getBlock() instanceof LeverBlock;
		}

		/** Returns the shift that moves the middle of the block to the location. */
		private Vec3i ShiftTo(Spot spot) {
			return Vec3i.ZERO
				.relative(this.m_surface.support().getOpposite(), this.m_surface.layer() * (int) MIDDLE)
				.relative(this.m_surface.UAxis(), (int) Math.floor(spot.u - this.m_center.u + 0.5))
				.relative(this.m_surface.VAxis(), (int) Math.floor(spot.v - this.m_center.v + 0.5));
		}

		/** Returns the box around the hitbox at the spot. */
		private AABB BoundsAt(Spot spot) {
			Vec3i shift = this.ShiftTo(spot);
			return this.m_bounds.move(shift.getX() / 16.0, shift.getY() / 16.0, shift.getZ() / 16.0);
		}
	}
}
