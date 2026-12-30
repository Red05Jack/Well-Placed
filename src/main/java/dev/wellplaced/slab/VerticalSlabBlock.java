package dev.wellplaced.slab;

import dev.wellplaced.part.PartFocus;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A slab that stands upright on one side of its block space. Its behavior is the behavior of the original slab. */
public class VerticalSlabBlock extends Block implements SimpleWaterloggedBlock {
	/** The side of the block space that the slab touches. */
	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

	/** The slab whose properties are copied, because the super constructor already needs them. */
	private static final ThreadLocal<SlabBlock> TEMPLATE = new ThreadLocal<>();

	private final SlabBlock m_slab;

	/** Creates the upright form of a slab. */
	protected VerticalSlabBlock(SlabBlock slab, BlockBehaviour.Properties properties) {
		super(Remember(slab, properties));
		this.m_slab = slab;
		this.registerDefaultState(this.StateOf(slab.defaultBlockState(), Direction.NORTH));
	}

	/** Remembers the slab, because its properties are needed before the constructor is finished. */
	private static BlockBehaviour.Properties Remember(SlabBlock slab, BlockBehaviour.Properties properties) {
		TEMPLATE.set(slab);
		return properties;
	}

	/** Whether the vertical form has the property of the slab too. */
	private static boolean IsShared(Property<?> property) {
		return property != SlabBlock.TYPE && !property.getName().equals(FACING.getName());
	}

	/** Copies the values of all properties that both states have. */
	private static BlockState CopyProperties(BlockState from, BlockState to) {
		BlockState result = to;
		for (Property<?> property : from.getProperties()) {
			if (IsShared(property) && result.hasProperty(property)) {
				result = CopyProperty(from, result, property);
			}
		}

		return result;
	}

	/** Copies the value of one property. */
	private static <T extends Comparable<T>> BlockState CopyProperty(BlockState from, BlockState to, Property<T> property) {
		return to.setValue(property, from.getValue(property));
	}

	/** Returns the lower slab that behaves like the state. */
	static BlockState SlabStateOf(SlabBlock slab, BlockState state) {
		return CopyProperties(state, slab.defaultBlockState());
	}

	/** Returns the slab that this block is the upright form of. */
	public SlabBlock Slab() {
		return this.m_slab;
	}

	/** Returns the lower slab that behaves like the state. */
	public BlockState SlabState(BlockState state) {
		return SlabStateOf(this.m_slab, state);
	}

	/** Returns the vertical form of a state of the slab. */
	public BlockState StateOf(BlockState slabState, Direction facing) {
		return CopyProperties(slabState, this.stateDefinition.any()).setValue(FACING, facing);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
		TEMPLATE.get().defaultBlockState().getProperties().stream().filter(VerticalSlabBlock::IsShared).forEach(builder::add);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return VerticalSlabs.Shape(state.getValue(FACING));
	}

	@Override
	protected boolean useShapeForLightOcclusion(BlockState state) {
		return true;
	}

	@Override
	protected FluidState getFluidState(BlockState state) {
		return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource() : super.getFluidState(state);
	}

	@Override
	protected boolean isPathfindable(BlockState state, PathComputationType type) {
		return this.SlabState(state).isPathfindable(type);
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
	}

	@Override
	public Item asItem() {
		return this.m_slab.asItem();
	}

	@Override
	protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
		return this.SlabState(state).getDrops(params);
	}

	@Override
	protected boolean isRandomlyTicking(BlockState state) {
		// The super constructor calls this method too early.
		return this.m_slab != null && this.SlabState(state).isRandomlyTicking();
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		PartFocus.Disguise(level, pos, state, shown -> {
			shown.randomTick(level, pos, random);
			return null;
		});
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		PartFocus.Disguise(level, pos, state, shown -> {
			shown.tick(level, pos, random);
			return null;
		});
	}

	@Override
	protected InteractionResult useItemOn(
		ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit
	) {
		return PartFocus.Disguise(level, pos, state, shown -> shown.useItemOn(stack, level, player, hand, hit));
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		return PartFocus.Disguise(level, pos, state, shown -> shown.useWithoutItem(level, player, hit));
	}

	@Override
	protected void entityInside(
		BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean isPrecise
	) {
		PartFocus.Disguise(level, pos, state, shown -> {
			shown.entityInside(level, pos, entity, effects, isPrecise);
			return null;
		});
	}

	@Override
	public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
		PartFocus.Disguise(level, pos, state, shown -> {
			this.m_slab.stepOn(level, pos, shown, entity);
			return null;
		});
	}

	@Override
	public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, double fallDistance) {
		PartFocus.Disguise(level, pos, state, shown -> {
			this.m_slab.fallOn(level, shown, pos, entity, fallDistance);
			return null;
		});
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		this.m_slab.animateTick(this.SlabState(state), level, pos, random);
	}
}
