package dev.wellplaced.part;

import dev.wellplaced.mixin.PistonStructureResolverAccess;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Moves the heights and parts of pushed blocks along with them. */
public final class PistonLoad {
	private final Map<BlockPos, PartCell> m_cells = new HashMap<>();

	/**
	 * Takes all data off the blocks that are about to move. Parts that pistons destroy drop. A client does nothing, because the new data
	 * from the server arrives before it starts to move the blocks.
	 */
	public static PistonLoad TakeOff(Level level, List<BlockPos> pushed) {
		PistonLoad load = new PistonLoad();
		if (!(level instanceof ServerLevel serverLevel)) {
			return load;
		}

		for (BlockPos pos : pushed) {
			PartCell cell = PartStorage.Cell(level, pos);
			if (cell.IsEmpty()) {
				continue;
			}

			cell.Parts().stream().filter(part -> !IsMovable(part)).forEach(part ->
				PartFocus.Run(serverLevel, pos, part.Slot(), () -> serverLevel.destroyBlock(pos, true))
			);
			load.m_cells.put(pos.immutable(), PartStorage.Cell(level, pos).Filter(PistonLoad::IsMovable));
			PartStorage.SetCell(level, pos, PartCell.EMPTY);
		}

		return load;
	}

	/** Puts the data where the blocks are going. */
	public void PutDown(Level level, Direction direction) {
		this.m_cells.forEach((pos, cell) -> {
			if (level.getBlockState(pos.relative(direction)).is(Blocks.MOVING_PISTON)) {
				PartStorage.SetCell(level, pos.relative(direction), cell);
			}
		});
	}

	/** Gives the head of a piston the same height as its base. */
	public static void PlaceHead(Level level, BlockPos pistonPos, Direction direction) {
		Part base = PartStorage.Cell(level, pistonPos).Main();
		BlockPos headPos = pistonPos.relative(direction);
		if (base != null && !level.isClientSide() && level.getBlockEntity(headPos) instanceof PistonMovingBlockEntity head && head.isSourcePiston()) {
			PartStorage.SetCell(level, headPos, PartCell.EMPTY.WithMain(base.WithState(head.getMovedState())));
		}
	}

	/** Whether no pushed block would end up inside of another block. */
	public static boolean CanMove(PistonStructureResolver resolver, Direction pistonDirection, boolean isExtending) {
		PistonStructureResolverAccess access = (PistonStructureResolverAccess) resolver;
		Level level = access.wellplaced$level();
		Set<BlockPos> moving = new HashSet<>(resolver.getToPush());
		moving.addAll(resolver.getToDestroy());
		BlockPos headPos = access.wellplaced$pistonPos().relative(pistonDirection);
		if (isExtending && !IsFree(level, headPos, Shapes.block(), moving)) {
			return false;
		}

		for (BlockPos pos : resolver.getToPush()) {
			BlockPos target = pos.relative(resolver.getPushDirection());
			VoxelShape shape = Spaces.Main(level, pos);
			boolean isBlocked = !IsFree(level, target, shape, moving)
				|| ReachesInto(level, target, shape, Direction.DOWN, moving)
				|| ReachesInto(level, target, shape, Direction.UP, moving);
			if (isBlocked) {
				return false;
			}
		}

		return true;
	}

	/** Whether no block above or below reaches into the shape, apart from those that move away. */
	private static boolean IsFree(Level level, BlockPos pos, VoxelShape shape, Set<BlockPos> moving) {
		for (Direction direction : List.of(Direction.UP, Direction.DOWN)) {
			boolean isInTheWay = !moving.contains(pos.relative(direction))
				&& Shapes.joinIsNotEmpty(shape, Spaces.ProtrudingFrom(level, pos, direction, false), BooleanOp.AND);
			if (isInTheWay) {
				return false;
			}
		}

		return true;
	}

	/** Whether the shape reaches into a block above or below that does not move away. */
	private static boolean ReachesInto(Level level, BlockPos pos, VoxelShape shape, Direction direction, Set<BlockPos> moving) {
		BlockPos neighbor = pos.relative(direction);
		if (moving.contains(neighbor)) {
			return false;
		}

		VoxelShape occupied = Shapes.or(Spaces.Main(level, neighbor), PartStorage.Cell(level, neighbor).Outline()).move(direction.getUnitVec3());
		return Shapes.joinIsNotEmpty(shape, occupied, BooleanOp.AND);
	}

	/** Whether pistons move the part instead of destroying it. */
	private static boolean IsMovable(Part part) {
		PushReaction reaction = part.state().getPistonPushReaction();
		return reaction == PushReaction.PUSH_PULL || reaction == PushReaction.PUSH;
	}
}
