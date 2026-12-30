package dev.wellplaced.slab;

import dev.wellplaced.WellPlaced;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.registry.RegistryEntryAddedCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** Creates a vertical form for every slab of every mod. */
public final class VerticalSlabs {
	private static final String SLAB_SUFFIX = "_slab";
	private static final String VERTICAL_SUFFIX = "_vertical_slab";
	private static final Map<Block, VerticalSlabBlock> FORMS = Collections.synchronizedMap(new IdentityHashMap<>());

	private static final VoxelShape NORTH = Block.box(0.0, 0.0, 0.0, 16.0, 16.0, 8.0);
	private static final VoxelShape SOUTH = Block.box(0.0, 0.0, 8.0, 16.0, 16.0, 16.0);
	private static final VoxelShape WEST = Block.box(0.0, 0.0, 0.0, 8.0, 16.0, 16.0);
	private static final VoxelShape EAST = Block.box(8.0, 0.0, 0.0, 16.0, 16.0, 16.0);

	private VerticalSlabs() {
	}

	/** Adds the forms of all slabs that exist and of those that other mods register later. */
	public static void Register() {
		RegistryEntryAddedCallback.event(BuiltInRegistries.BLOCK).register((rawId, id, block) -> AddForm(id, block));
		List<Holder.Reference<Block>> existing = new ArrayList<>(BuiltInRegistries.BLOCK.listElements().toList());
		existing.forEach(holder -> AddForm(holder.key().identifier(), holder.value()));
	}

	/** Returns the vertical form of the slab, or null if the block has none. */
	public static @Nullable VerticalSlabBlock FormOf(Block block) {
		return FORMS.get(block);
	}

	/** Returns all upright slabs. */
	public static Collection<VerticalSlabBlock> All() {
		return List.copyOf(FORMS.values());
	}

	/** Returns the lying slab that behaves like the state. Other states stay the same. */
	public static BlockState Lying(BlockState state) {
		return state.getBlock() instanceof VerticalSlabBlock vertical ? vertical.SlabState(state) : state;
	}

	/** Returns the state with the orientation of another vertical slab, if it is a single slab. Other states stay the same. */
	public static BlockState Upright(BlockState state, BlockState orientation) {
		VerticalSlabBlock form = FormOf(state.getBlock());
		boolean isSingle = form != null && state.getValue(SlabBlock.TYPE) != SlabType.DOUBLE;
		return isSingle ? form.StateOf(state, orientation.getValue(VerticalSlabBlock.FACING)) : state;
	}

	/** Returns the half of the block space in the direction. */
	static VoxelShape Shape(Direction facing) {
		return switch (facing) {
			case SOUTH -> SOUTH;
			case WEST -> WEST;
			case EAST -> EAST;
			default -> NORTH;
		};
	}

	/** Creates the upright form of the block if it is a slab. */
	private static void AddForm(Identifier id, Block block) {
		if (!(block instanceof SlabBlock slab) || FORMS.containsKey(block)) {
			return;
		}

		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, FormId(id));
		BlockBehaviour.Properties properties = CopyProperties(slab).setId(key);
		VerticalSlabBlock form = slab instanceof WeatheringCopper ? new VerticalCopperSlabBlock(slab, properties) : new VerticalSlabBlock(slab, properties);
		FORMS.put(slab, form);
		Registry.register(BuiltInRegistries.BLOCK, key, form);
	}

	/** Worlds contain these names, so they must never change. */
	private static Identifier FormId(Identifier id) {
		String path = id.getPath();
		String name = path.endsWith(SLAB_SUFFIX) ? path.substring(0, path.length() - SLAB_SUFFIX.length()) : path;
		Identifier formId = WellPlaced.Id(id.getNamespace() + "/" + name + VERTICAL_SUFFIX);
		return BuiltInRegistries.BLOCK.containsKey(formId) ? WellPlaced.Id(id.getNamespace() + "/" + path + VERTICAL_SUFFIX) : formId;
	}

	/** Copies the properties of the slab. Its functions only know states of the slab, so they get one. */
	private static BlockBehaviour.Properties CopyProperties(SlabBlock slab) {
		return BlockBehaviour.Properties.ofFullCopy(slab)
			.overrideDescription(slab.getDescriptionId())
			.overrideLootTable(slab.getLootTable())
			.mapColor(state -> VerticalSlabBlock.SlabStateOf(slab, state).getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO))
			.lightLevel(state -> VerticalSlabBlock.SlabStateOf(slab, state).getLightEmission())
			.isValidSpawn((state, level, pos, type) -> VerticalSlabBlock.SlabStateOf(slab, state).isValidSpawn(level, pos, type))
			.isRedstoneConductor((state, level, pos) -> VerticalSlabBlock.SlabStateOf(slab, state).isRedstoneConductor(level, pos))
			.isSuffocating((state, level, pos) -> VerticalSlabBlock.SlabStateOf(slab, state).isSuffocating(level, pos))
			.isViewBlocking((state, level, pos, area) -> false)
			.emissiveRendering(state -> VerticalSlabBlock.SlabStateOf(slab, state).emissiveRendering());
	}
}
