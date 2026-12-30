package dev.wellplaced.part;

import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedstoneWallTorchBlock;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.Vec3;

/** Decides by shape which blocks can share a block space and how much of it they need. */
public final class SmallBlocks {
	private static final double HALF = 0.5;
	/** Grass and flowers are wider than half a block, but crops fill the whole block and stay alone. */
	private static final double WIDEST_PLANT = 13.0 / 16.0;
	private static final double TOLERANCE = 1.0E-6;

	/** The number of positions along each axis that show whether a hitbox has a random offset. */
	private static final int OFFSET_SAMPLES = 3;
	private static final Map<BlockState, VoxelShape> OUTLINES = new ConcurrentHashMap<>();
	private static final Map<BlockState, Integer> SLOTS = new ConcurrentHashMap<>();

	private SmallBlocks() {
	}

	/** The original hitbox without the random offset that some plants have. */
	public static VoxelShape Outline(BlockState state) {
		VoxelShape outline = OUTLINES.get(state);
		if (outline == null) {
			outline = MeasureOutline(state);
			OUTLINES.put(state, outline);
		}

		return outline;
	}

	/** The original hitbox, turned by 90 degrees around the direction to the wall if necessary. */
	public static VoxelShape Outline(BlockState state, boolean isTurned) {
		VoxelShape outline = Outline(state);
		if (!isTurned) {
			return outline;
		}

		boolean isAlongX = Support(state).getAxis() == Direction.Axis.X;
		VoxelShape turned = Shapes.empty();
		for (AABB box : outline.toAabbs()) {
			turned = Shapes.or(turned, Shapes.create(isAlongX
				? new AABB(box.minX, box.minZ, 1.0 - box.maxY, box.maxX, box.maxZ, 1.0 - box.minY)
				: new AABB(1.0 - box.maxY, box.minX, box.minZ, 1.0 - box.minY, box.maxX, box.maxZ)));
		}

		return turned;
	}

	/** Some plants move their hitbox together with their random offset, and others only move their picture. */
	private static VoxelShape MeasureOutline(BlockState state) {
		VoxelShape shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		Vec3 offset = state.getOffset(BlockPos.ZERO);
		boolean isMoved = BlockPos.betweenClosedStream(0, 0, 0, OFFSET_SAMPLES, 0, OFFSET_SAMPLES)
			.filter(pos -> !state.getOffset(pos).equals(offset))
			.anyMatch(pos -> Shapes.joinIsNotEmpty(shape, state.getShape(EmptyBlockGetter.INSTANCE, pos), BooleanOp.NOT_SAME));
		return isMoved ? shape.move(offset.reverse()) : shape;
	}

	/** The original collision without the random offset that some plants have. */
	public static VoxelShape Collision(BlockState state) {
		return state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty()).move(state.getOffset(BlockPos.ZERO).reverse());
	}

	/** Returns how many quadrants the block needs, or 0 if it cannot share a block space. */
	public static int Slots(BlockState state) {
		Integer slots = SLOTS.get(state);
		if (slots == null) {
			slots = CountSlots(state);
			SLOTS.put(state, slots);
		}

		return slots;
	}

	/** Whether the block can stand next to other small blocks. */
	public static boolean CanShare(BlockState state) {
		return Slots(state) > 0 && !IsRow(state.getBlock());
	}

	/** Returns the direction to the surface that carries the block. */
	public static Direction Support(BlockState state) {
		if (state.hasProperty(BlockStateProperties.ATTACH_FACE)) {
			return switch (state.getValue(BlockStateProperties.ATTACH_FACE)) {
				case FLOOR -> Direction.DOWN;
				case CEILING -> Direction.UP;
				case WALL -> state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
			};
		}

		if (state.hasProperty(BlockStateProperties.HANGING)) {
			return state.getValue(BlockStateProperties.HANGING) ? Direction.UP : Direction.DOWN;
		}

		if (state.getBlock() instanceof CocoaBlock) {
			return state.getValue(CocoaBlock.FACING);
		}

		Part centered = new Part(0, Direction.DOWN, Vec3i.ZERO, state);
		Direction facing = state.getOptionalValue(BlockStateProperties.FACING)
			.or(() -> state.getOptionalValue(BlockStateProperties.HORIZONTAL_FACING))
			.orElse(Direction.UP);
		if (centered.Reaches(facing.getOpposite())) {
			return facing.getOpposite();
		}

		return Stream.of(Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST)
			.filter(centered::Reaches).findFirst().orElse(Direction.DOWN);
	}

	/** Fences and similar blocks that form rows. */
	public static boolean IsRow(Block block) {
		return block instanceof CrossCollisionBlock || block instanceof WallBlock || block instanceof FenceGateBlock;
	}

	/**
	 * Decides which block of a shared space is the main block, because other mods and shaders only see that one. Fences come first, and
	 * plants come last, so nothing else waves in the wind like a plant.
	 */
	public static int Priority(BlockState state) {
		Block block = state.getBlock();
		if (IsRow(block)) {
			return 2;
		}

		return block instanceof VegetationBlock || block instanceof GrowingPlantBlock || state.hasOffsetFunction() ? 0 : 1;
	}

	/** Measures the block. The result never changes, so it is only done once per state. */
	private static int CountSlots(BlockState state) {
		Block block = state.getBlock();
		VoxelShape outline = Outline(state);
		if (outline.isEmpty() || state.hasBlockEntity() || IsExcluded(block)) {
			return 0;
		}

		if (IsWide(block)) {
			return 2;
		}

		AABB bounds = outline.bounds();
		int thinAxes = 0;
		for (Direction.Axis axis : Direction.Axis.values()) {
			thinAxes += Size(bounds, axis) <= HALF + TOLERANCE ? 1 : 0;
		}

		return thinAxes >= 2 || IsSmallPlant(state, bounds) ? 1 : 0;
	}

	/** Returns how many layers the block reaches away from its support. */
	public static int Depth(BlockState state, Direction support) {
		AABB bounds = Outline(state).bounds();
		boolean isNegative = support.getAxisDirection() == Direction.AxisDirection.NEGATIVE;
		double reach = isNegative ? bounds.max(support.getAxis()) : 1.0 - bounds.min(support.getAxis());
		return reach > HALF + TOLERANCE ? 2 : 1;
	}

	/** Returns the size of the box along the axis. */
	private static double Size(AABB bounds, Direction.Axis axis) {
		return bounds.max(axis) - bounds.min(axis);
	}

	/** Whether the block always needs two quadrants. */
	private static boolean IsWide(Block block) {
		return block instanceof LeverBlock
			|| block instanceof WallTorchBlock
			|| block instanceof RedstoneWallTorchBlock
			|| IsRow(block);
	}

	/** Whether the block stays alone although it is small. */
	private static boolean IsExcluded(Block block) {
		return block instanceof DoorBlock || block instanceof DoublePlantBlock || block instanceof RedstoneWireBlock;
	}

	/** Whether the block is a plant like grass or a flower. */
	private static boolean IsSmallPlant(BlockState state, AABB bounds) {
		return state.getBlock() instanceof VegetationBlock
			&& Collision(state).isEmpty()
			&& bounds.getXsize() <= WIDEST_PLANT + TOLERANCE
			&& bounds.getZsize() <= WIDEST_PLANT + TOLERANCE;
	}
}
