package dev.wellplaced.part;

import dev.wellplaced.slab.VerticalSlabs;
import java.util.ArrayList;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * While a focus is active, the level shows one part at its position instead of the main block. Vanilla code can then place, use, change,
 * and break the part as if it were a normal block, and the main block is never touched.
 */
public final class PartFocus {
	private static final ThreadLocal<@Nullable PartFocus> CURRENT = new ThreadLocal<>();

	private final Thread m_thread = Thread.currentThread();
	private final Level m_level;
	private final BlockPos m_pos;
	private final @Nullable PlaceTarget m_target;
	private final boolean m_isView;
	/** The upright slab that looks like a lying one, or null. */
	private final @Nullable BlockState m_disguised;
	/** The focus that was active before an upright slab was disguised. */
	private final @Nullable PartFocus m_outer;
	private @Nullable Part m_part;
	private BlockState m_state;
	/** The part has turned into a normal block, for example a tree trunk. From then on, everything concerns the main block. */
	private boolean m_isDetached;

	/** Creates a focus without a saved main block. */
	private PartFocus(Level level, BlockPos pos, @Nullable PlaceTarget target, @Nullable Part part, BlockState state, boolean isView) {
		this(level, pos, target, part, state, isView, null, null);
	}

	/** Creates a focus. The outer one becomes active again afterwards. */
	private PartFocus(
		Level level, BlockPos pos, @Nullable PlaceTarget target, @Nullable Part part, BlockState state, boolean isView,
		@Nullable BlockState disguised, @Nullable PartFocus outer
	) {
		this.m_level = level;
		this.m_pos = pos.immutable();
		this.m_target = target;
		this.m_part = part;
		this.m_state = state;
		this.m_isView = isView;
		this.m_disguised = disguised;
		this.m_outer = outer;
	}

	/** Runs the action with the slot in focus. Without a slot, the action runs normally. */
	public static <T> T Call(Level level, BlockPos pos, int slot, Supplier<T> action) {
		PartFocus active = At(level, pos);
		if (slot == PartSlots.NONE || active != null && active.Slot() == slot) {
			return action.get();
		}

		Part part = PartStorage.Cell(level, pos).PartIn(slot);
		return Swap(level, new PartFocus(level, pos, null, part, part == null ? Blocks.AIR.defaultBlockState() : part.state(), false), action);
	}

	/** Runs the action with the slot in focus. Without a slot, the action runs normally. */
	public static void Run(Level level, BlockPos pos, int slot, Runnable action) {
		Call(level, pos, slot, () -> {
			action.run();
			return null;
		});
	}

	/** Runs the action once for every part that is still there when its turn comes. */
	public static void ForEach(Level level, BlockPos pos, List<Part> parts, Consumer<BlockState> action) {
		for (Part part : parts) {
			BlockState state = PartStorage.State(level, pos, part.Slot());
			if (!state.isAir()) {
				Run(level, pos, part.Slot(), () -> action.accept(state));
			}
		}
	}

	/** Runs the action while the target looks like an empty block space. The first block that is set there becomes a new part. */
	public static <T> T Place(Level level, PlaceTarget target, Supplier<T> action) {
		T result = Swap(level, new PartFocus(level, target.pos(), target, null, Blocks.AIR.defaultBlockState(), false), action);
		if (level instanceof ServerLevel serverLevel) {
			MainBlockEvents.SortByPriority(serverLevel, target.pos());
		}

		return result;
	}

	/** Runs the action while the level shows another state at the position. It cannot be changed. */
	public static <T> T Pretend(Level level, BlockPos pos, BlockState state, Supplier<T> action) {
		return Swap(level, new PartFocus(level, pos, null, null, state, true), action);
	}

	/**
	 * Runs the behavior of a slab for its upright form. Meanwhile, the level shows the lying slab, and what replaces it is placed upright.
	 *
	 * @param action gets the lying slab
	 */
	public static <T> T Disguise(Level level, BlockPos pos, BlockState upright, Function<BlockState, T> action) {
		BlockState shown = VerticalSlabs.Lying(upright);
		PartFocus outer = Active(level);
		return Swap(level, new PartFocus(level, pos, null, null, shown, false, upright, outer), () -> action.apply(shown));
	}

	/** Runs the action with the normal view of the level. */
	public static <T> T Suspend(Level level, Supplier<T> action) {
		return Active(level) == null ? action.get() : Swap(level, null, action);
	}

	/** Returns the active focus of the calling thread, or null. */
	public static @Nullable PartFocus Active(Object level) {
		PartFocus focus = level instanceof FocusHolder holder ? holder.wellplaced$focus() : null;
		return focus != null && focus.m_thread == Thread.currentThread() ? focus : null;
	}

	/** Returns the active focus of the calling thread if it is at the position, or null. */
	public static @Nullable PartFocus At(Object level, BlockPos pos) {
		PartFocus focus = Active(level);
		return focus != null && focus.m_pos.equals(pos) ? focus : null;
	}

	/** Returns the state that packets about the position must contain. A client must never see a part as the main block. */
	public static BlockState StateForPacket(BlockPos pos, BlockState state) {
		PartFocus focus = CURRENT.get();
		return focus != null && focus.m_pos.equals(pos) ? focus.MainState() : state;
	}

	/** Replaces the active focus while the action runs. */
	private static <T> T Swap(Level level, @Nullable PartFocus focus, Supplier<T> action) {
		FocusHolder holder = (FocusHolder) level;
		PartFocus previous = holder.wellplaced$focus();
		PartFocus previousOnThread = CURRENT.get();
		holder.wellplaced$setFocus(focus);
		CURRENT.set(focus);
		try {
			return action.get();
		} finally {
			holder.wellplaced$setFocus(previous);
			CURRENT.set(previousOnThread);
		}
	}

	/** Returns the state that the level shows. */
	public BlockState State() {
		return this.m_isDetached ? this.MainState() : this.m_state;
	}

	/** Returns the slot of the part, or NONE while there is no part. */
	public int Slot() {
		if (this.m_disguised != null) {
			return this.IsOuterHere() ? this.m_outer.Slot() : PartSlots.NONE;
		}

		return this.m_part == null ? PartSlots.NONE : this.m_part.Slot();
	}

	/** Returns the distance of the part from the normal position of a block. */
	public Vec3 Offset() {
		if (this.m_disguised != null) {
			return this.IsOuterHere() ? this.m_outer.Offset() : Vec3.ZERO;
		}

		return this.m_part == null || this.m_isDetached ? Vec3.ZERO : this.m_part.Offset();
	}

	/** Returns the offset for the state. A block that is about to be placed goes to its future position. */
	public Vec3 OffsetFor(BlockState other) {
		Part part = this.PartFor(other);
		return part == null ? Vec3.ZERO : part.Offset();
	}

	/** Returns the part with the state. If the block is about to be placed, this is the future part, or null if there is no space. */
	public @Nullable Part PartFor(BlockState other) {
		if (this.m_part != null) {
			return this.m_part.WithState(other);
		}

		Plan plan = this.MakePlan(other);
		return plan == null ? null : plan.added();
	}

	/** Whether the state belongs to the part and not to the main block. */
	public boolean Concerns(BlockState other) {
		return !this.m_isView && !this.m_isDetached && this.m_disguised == null && (other == this.m_state || other != this.MainState());
	}

	/**
	 * Places, replaces, or removes the part. A liquid is what remains of a removed waterlogged block, so it also removes the part. The
	 * client only changes its local view, because the server sends the result.
	 */
	public boolean SetState(BlockState newState, @Block.UpdateFlags int flags, int limit) {
		if (this.m_isView) {
			return false;
		}

		if (this.m_disguised != null) {
			this.m_state = newState;
			BlockState upright = VerticalSlabs.Upright(newState, this.m_disguised);
			return Swap(this.m_level, this.m_outer, () -> this.m_level.setBlock(this.m_pos, upright, flags, limit));
		}

		BlockState replacement = newState.getBlock() instanceof LiquidBlock ? Blocks.AIR.defaultBlockState() : newState;
		boolean isStillHalf = PartSlots.IsHalf(this.m_state) && PartSlots.IsHalf(replacement);
		boolean isStillSmall = isStillHalf || replacement.isAir() || SmallBlocks.CanShare(replacement) || replacement.is(this.m_state.getBlock());
		if (this.m_isDetached || !isStillSmall && this.m_target == null) {
			return this.Detach(newState, flags, limit);
		}

		if (replacement == this.m_state) {
			return false;
		}

		if (this.m_part == null) {
			return this.Add(replacement, flags, limit);
		}

		PartCell cell = PartStorage.Cell(this.m_level, this.m_pos);
		if (this.m_state.isAir()) {
			// The part was only removed for a moment, for example because a tree did not find enough space.
			int reserved = cell.Parts().stream().mapToInt(Part::octants).reduce(0, (first, second) -> first | second);
			if ((reserved & this.m_part.octants()) != 0) {
				return false;
			}

			List<Part> parts = new ArrayList<>(cell.Parts());
			parts.add(this.m_part.WithState(replacement));
			cell = cell.WithParts(parts);
		} else {
			cell = cell.WithState(this.m_part.Slot(), replacement);
		}

		this.Store(cell, replacement, flags, limit);
		return true;
	}

	/** Removes the part and lets the new block take the whole block space. */
	private boolean Detach(BlockState newState, @Block.UpdateFlags int flags, int limit) {
		if (!this.m_isDetached && this.m_level instanceof ServerLevel && SmallBlocks.Slots(this.MainState()) > 0) {
			Block.dropResources(this.MainState(), this.m_level, this.m_pos);
		}

		if (!this.m_isDetached && this.m_part != null && this.m_level instanceof ServerLevel) {
			PartStorage.SetCell(
				this.m_level, this.m_pos, PartStorage.Cell(this.m_level, this.m_pos).WithState(this.m_part.Slot(), Blocks.AIR.defaultBlockState())
			);
		}

		this.m_isDetached = true;
		return Suspend(this.m_level, () -> this.m_level.setBlock(this.m_pos, newState, flags, limit));
	}

	/** Places a new part, or a main block that is not in the middle. */
	private boolean Add(BlockState wanted, @Block.UpdateFlags int flags, int limit) {
		Plan plan = this.MakePlan(wanted);
		if (plan == null) {
			return false;
		}

		BlockState newState = plan.added().state();

		this.m_part = plan.added();
		if (plan.isMain()) {
			this.m_state = newState;
			boolean isPlaced = Suspend(this.m_level, () -> this.m_level.setBlock(this.m_pos, newState, flags, limit));
			if (isPlaced) {
				plan.cells().forEach((pos, cell) -> PartStorage.SetCell(this.m_level, pos, cell));
				this.RefreshRows();
			}

			return isPlaced;
		}

		if (this.m_level instanceof ServerLevel) {
			plan.cells().forEach((pos, cell) -> {
				if (!pos.equals(this.m_pos)) {
					PartStorage.SetCell(this.m_level, pos, cell);
				}
			});
		}

		this.Store(plan.cells().get(this.m_pos), newState, flags, limit);
		if (PartSlots.IsHalf(newState)) {
			this.DryMain();
		}

		return true;
	}

	/** The change may influence the connections of fences in this block space and next to it. */
	private void RefreshRows() {
		if (this.m_level instanceof ServerLevel level) {
			Suspend(level, () -> {
				Rows.RefreshAround(level, this.m_pos);
				CornerArranger.ArrangeAround(level, this.m_pos);
				return null;
			});
		}
	}

	/** Two halves leave no space for water. */
	private void DryMain() {
		BlockState main = this.MainState();
		if (main.getValueOrElse(BlockStateProperties.WATERLOGGED, false)) {
			Suspend(this.m_level, () -> this.m_level.setBlockAndUpdate(this.m_pos, main.setValue(BlockStateProperties.WATERLOGGED, false)));
		}
	}

	/** Whether the focus before the disguise concerns the same block space. */
	private boolean IsOuterHere() {
		return this.m_outer != null && this.m_outer.m_pos.equals(this.m_pos);
	}

	/** Stores the changed cell on the server and does what a level does after a normal block change. */
	private void Store(PartCell cell, BlockState newState, @Block.UpdateFlags int flags, int limit) {
		BlockState oldState = this.m_state;
		this.m_state = newState;
		if (!(this.m_level instanceof ServerLevel level)) {
			return;
		}

		PartStorage.SetCell(level, this.m_pos, cell);
		boolean isMovedByPiston = (flags & Block.UPDATE_MOVE_BY_PISTON) != 0;
		boolean updatesNeighbors = (flags & Block.UPDATE_NEIGHBORS) != 0;
		if (!oldState.is(newState.getBlock()) && (updatesNeighbors || isMovedByPiston)) {
			oldState.affectNeighborsAfterRemoval(level, this.m_pos, isMovedByPiston);
		}

		if ((flags & Block.UPDATE_SKIP_ON_PLACE) == 0) {
			newState.onPlace(level, this.m_pos, oldState, isMovedByPiston);
		}

		if (updatesNeighbors) {
			level.updateNeighborsAt(this.m_pos, oldState.getBlock());
		}

		if ((flags & Block.UPDATE_KNOWN_SHAPE) == 0 && limit > 0) {
			int neighborFlags = flags & ~(Block.UPDATE_NEIGHBORS | Block.UPDATE_SUPPRESS_DROPS);
			Suspend(level, () -> {
				this.MainState().updateNeighbourShapes(level, this.m_pos, neighborFlags, limit - 1);
				return null;
			});
			this.RefreshRows();
		}
	}

	/** Returns the state of the main block while a part is in focus. */
	private BlockState MainState() {
		return PartStorage.MainBlock(this.m_level, this.m_pos);
	}

	/** Finds the place for the block and for everything that has to move. Returns null if there is no space. */
	private @Nullable Plan MakePlan(BlockState newState) {
		if (this.m_target != null && PartSlots.IsHalf(newState)) {
			return this.MakeHalfPlan(newState);
		}

		if (this.m_target != null && SmallBlocks.IsRow(newState.getBlock())) {
			return this.MakeRowPlan(newState);
		}

		if (this.m_target == null || !SmallBlocks.CanShare(newState)) {
			return null;
		}

		Direction support = this.m_target.surface().support();
		boolean isAttached = SmallBlocks.Support(newState) == support || new Part(0, support, BlockPos.ZERO, newState).Spans(support.getAxis());
		boolean isMain = !PartSlots.CanHoldParts(this.m_level, this.m_pos, this.MainState());
		boolean isDrowned = !isMain && !this.MainState().getFluidState().isEmpty() && newState.getFluidState().isEmpty();
		if (!isAttached || isDrowned) {
			return null;
		}

		PartCell cell = PartStorage.Cell(this.m_level, this.m_pos);
		Part row = Rows.Main(this.m_level, this.m_pos);
		PartArranger.Result result = row == null
			? PartArranger.Add(cell, PartStorage.MainPart(this.m_level, this.m_pos), newState, this.m_target)
			: RowArranger.AddSmall(this.m_level, cell, row, newState, this.m_target);
		return result == null || this.IsBlockedOutside(result.added()) ? null : this.Complete(result, isMain);
	}

	/** Puts a fence next to the other blocks, or into an empty space in line with the fence that was clicked. */
	private @Nullable Plan MakeRowPlan(BlockState newState) {
		BlockState main = this.MainState();
		PartCell cell = PartStorage.Cell(this.m_level, this.m_pos);
		if (PartSlots.IsOpen(main)) {
			Part placed = new Part(0, Direction.DOWN, this.m_target.stack() == null ? Vec3i.ZERO : this.m_target.stack().shift(), newState);
			Part connected = Rows.ConnectAll(this.m_level, this.m_pos, new Rows.Setting(placed, List.of(), 0));
			return new Plan(connected, Map.of(this.m_pos, cell.WithMain(connected)), true);
		}

		boolean isWet = !main.getFluidState().isEmpty();
		if (isWet && !newState.hasProperty(BlockStateProperties.WATERLOGGED)) {
			return null;
		}

		BlockState soaked = newState.trySetValue(BlockStateProperties.WATERLOGGED, isWet);
		PartArranger.Result result = RowArranger.AddRow(this.m_level, cell, soaked, this.m_target);
		return result == null ? null : this.Complete(result, false);
	}

	/** Adds everything that is stacked on the moved blocks. Returns null if something has no space. */
	private @Nullable Plan Complete(PartArranger.Result result, boolean isMain) {

		Map<BlockPos, PartCell> followers = Stacks.Follow(this.m_level, this.m_pos, result.moves());
		if (followers == null) {
			return null;
		}

		Part added = result.added();
		Map<BlockPos, PartCell> cells = new LinkedHashMap<>(followers);
		cells.put(this.m_pos, isMain ? result.cell().Filter(part -> part != added).WithMain(added) : result.cell());
		return new Plan(added, cells, isMain);
	}

	/** Puts a slab into the free half of the space. Its border in the block space is the outer one, so it stays when the main block goes. */
	private @Nullable Plan MakeHalfPlan(BlockState newState) {
		PartCell cell = PartStorage.Cell(this.m_level, this.m_pos);
		int octants = this.m_target.surface().Octants(Surface.ALL_QUADRANTS, 1);
		int occupied = cell.Parts().stream().mapToInt(Part::octants).reduce(this.m_target.blocked(), (first, second) -> first | second);
		if ((octants & occupied) != 0) {
			return null;
		}

		Part added = new Part(octants, this.m_target.surface().support(), BlockPos.ZERO, newState);
		List<Part> parts = new ArrayList<>(cell.Parts());
		parts.add(added);
		return new Plan(added, Map.of(this.m_pos, cell.WithParts(parts)), false);
	}

	/** Whether the part reaches out of its block space into something else. */
	private boolean IsBlockedOutside(Part part) {
		Direction outward = part.support().getOpposite();
		AABB bounds = part.Bounds().deflate(1.0E-6);
		boolean isInside = bounds.maxY <= 1.0 && bounds.minY >= 0.0 && bounds.maxX <= 1.0 && bounds.minX >= 0.0 && bounds.maxZ <= 1.0 && bounds.minZ >= 0.0;
		if (isInside || Surface.Of(part).layer() == 0) {
			return false;
		}

		BlockPos next = this.m_pos.relative(outward);
		VoxelShape occupied = Shapes.or(
			PartStorage.MainBlock(this.m_level, next).getShape(this.m_level, next), PartStorage.Cell(this.m_level, next).Outline()
		);
		VoxelShape outside = part.Outline().move(outward.getUnitVec3().scale(-1.0));
		return Shapes.joinIsNotEmpty(occupied, outside, BooleanOp.AND);
	}

	/**
	 * The complete result of a placement.
	 *
	 * @param cells all cells that change
	 * @param isMain whether the block becomes the main block, because the space is empty
	 */
	private record Plan(Part added, Map<BlockPos, PartCell> cells, boolean isMain) {
	}
}
