package dev.wellplaced.part;

import dev.wellplaced.mixin.BlockBehaviourAccess;
import java.util.ArrayList;
import java.util.function.UnaryOperator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** Finds fences and similar blocks in the world and decides which of them are connected. */
public final class Rows {
	private static final @Block.UpdateFlags int REFRESH_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
	/** One changed connection can make space for another one. */
	private static final int REFRESH_PASSES = 3;

	private Rows() {
	}

	/** Returns the fence that is the main block with its place, or null. */
	public static @Nullable Part Main(Level level, BlockPos pos) {
		return MainAs(level, pos, PartStorage.MainBlock(level, pos));
	}

	/** Returns the place of the state as the main block, or null if it is no fence. */
	public static @Nullable Part MainAs(Level level, BlockPos pos, BlockState state) {
		if (!SmallBlocks.IsRow(state.getBlock())) {
			return null;
		}

		Part main = PartStorage.Cell(level, pos).Main();
		boolean isPlaced = main != null && main.state().is(state.getBlock());
		return new Part(
			RowShape.Octants(state, isPlaced ? main.shift() : Vec3i.ZERO), Direction.DOWN, isPlaced ? main.shift() : Vec3i.ZERO, state, isPlaced ? main.bends() : 0
		);
	}

	/** Returns all fences in the block space. */
	public static List<Part> At(Level level, BlockPos pos) {
		Part main = Main(level, pos);
		List<Part> rows = new ArrayList<>(main == null ? List.of() : List.of(main));
		PartStorage.Cell(level, pos).Parts().stream().filter(Part::IsRow).forEach(rows::add);
		return rows;
	}

	/** Returns the octants that belong to everything in the block space except for the given fence. */
	public static int OthersMask(Level level, BlockPos pos, Part row) {
		int mask = 0;
		for (Part part : PartStorage.Cell(level, pos).Parts()) {
			mask |= part.IsRow() && part.shift().equals(row.shift()) ? 0 : part.octants();
		}

		Part main = Main(level, pos);
		if (main != null) {
			return main.shift().equals(row.shift()) ? mask : mask | main.octants();
		}

		Part small = PartStorage.MainPart(level, pos);
		return mask | (small == null ? Octants.Touched(Spaces.Main(level, pos)) : small.octants());
	}

	/** Returns the state of a fence after a change of a neighbor. The vanilla rules decide which types connect. */
	public static Link Connect(Level level, BlockPos pos, Setting self, Direction direction, UnaryOperator<BlockState> vanilla, BlockState neighbor) {
		BlockPos neighborPos = pos.relative(direction);
		Direction.Axis across = RowShape.Across(direction);
		int ownShift = self.row().shift().get(across);
		if ((RowShape.ArmOctants(self.row().shift(), direction) & self.reserved()) != 0) {
			return new Link(vanilla.apply(Blocks.AIR.defaultBlockState()), false);
		}

		List<Part> others = At(level, neighborPos);
		if (others.isEmpty()) {
			return new Link(vanilla.apply(neighbor), false);
		}

		boolean hasPartner = others.stream().anyMatch(other -> other.shift().get(across) == ownShift);
		for (Part other : others) {
			boolean isAligned = other.shift().get(across) == ownShift;
			boolean isTaken = self.rows().stream().anyMatch(row -> row.shift().get(across) == other.shift().get(across));
			boolean isReached = (RowShape.ArmOctants(other.shift(), direction.getOpposite()) & OthersMask(level, neighborPos, other)) == 0;
			if (isReached && (isAligned || !hasPartner && !isTaken)) {
				BlockState connected = vanilla.apply(other.state());
				if (RowShape.IsConnected(connected, direction)) {
					boolean canBend = !(connected.getBlock() instanceof FenceGateBlock);
					return new Link(connected, canBend && !isAligned && ownShift != 0);
				}
			}
		}

		return new Link(vanilla.apply(PartStorage.MainPart(level, neighborPos) != null || Main(level, neighborPos) != null ? Blocks.AIR.defaultBlockState() : neighbor), false);
	}

	/** Connects the fence with all neighbors. */
	public static Part ConnectAll(Level level, BlockPos pos, Setting self) {
		Part row = self.row();
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			BlockPos neighborPos = pos.relative(direction);
			BlockState state = row.state();
			Link link = Connect(level, pos, new Setting(row, self.rows(), self.reserved()), direction, neighbor ->
				((BlockBehaviourAccess) state.getBlock()).wellplaced$updateShape(state, level, level, pos, direction, neighborPos, neighbor, level.getRandom()),
				PartStorage.MainBlock(level, neighborPos)
			);
			int bends = link.isBent() ? row.bends() | RowShape.Bit(direction) : row.bends() & ~RowShape.Bit(direction);
			row = row.WithLinks(link.state(), bends);
		}

		return row;
	}

	/** Returns the surroundings of a fence that is already in the world. */
	public static Setting SettingOf(Level level, BlockPos pos, Part row) {
		List<Part> rows = At(level, pos).stream().filter(other -> !other.shift().equals(row.shift())).toList();
		return new Setting(row, rows, OthersMask(level, pos, row));
	}

	/** Whether nothing in the block space and around it can influence connections. */
	public static boolean IsPlain(Level level, BlockPos pos) {
		return PartStorage.Cell(level, pos).IsEmpty()
			&& Direction.Plane.HORIZONTAL.stream().allMatch(direction -> PartStorage.Cell(level, pos.relative(direction)).IsEmpty());
	}

	/** Updates the connections of the fences in the block space and next to it. */
	public static void RefreshAround(ServerLevel level, BlockPos pos) {
		boolean isChanged = true;
		for (int pass = 0; pass < REFRESH_PASSES && isChanged; pass++) {
			isChanged = Refresh(level, pos);
			for (Direction direction : Direction.Plane.HORIZONTAL) {
				isChanged |= Refresh(level, pos.relative(direction));
			}
		}
	}

	/** Updates the connections of the fences in the block space. Returns whether something changed. */
	public static boolean Refresh(ServerLevel level, BlockPos pos) {
		if (IsPlain(level, pos)) {
			return false;
		}

		boolean isChanged = false;
		for (Part row : At(level, pos)) {
			Part connected = ConnectAll(level, pos, SettingOf(level, pos, row));
			if (!connected.equals(row)) {
				Store(level, pos, row, connected);
				isChanged = true;
			}
		}

		return isChanged;
	}

	/** Saves the new connections of a fence, which is the main block or a part. */
	static void Store(ServerLevel level, BlockPos pos, Part old, Part connected) {
		PartCell cell = PartStorage.Cell(level, pos);
		if (cell.Parts().contains(old)) {
			PartStorage.SetCell(level, pos, cell.WithParts(cell.Parts().stream().map(part -> part == old || part.equals(old) ? connected : part).toList()));
			return;
		}

		if (cell.Main() != null) {
			PartStorage.SetCell(level, pos, cell.WithMain(connected));
		}

		if (connected.state() != old.state()) {
			PartFocus.Suspend(level, () -> level.setBlock(pos, connected.state(), REFRESH_FLAGS));
		}
	}

	/**
	 * A fence and what is in its block space.
	 *
	 * @param rows the other fences in the space
	 * @param reserved the octants of all other blocks in the space
	 */
	public record Setting(Part row, List<Part> rows, int reserved) {
	}

	/**
	 * The result of connecting a fence in one direction.
	 *
	 * @param isBent whether the fence has to bend to reach its neighbor
	 */
	public record Link(BlockState state, boolean isBent) {
	}
}
