package dev.wellplaced.part;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.Dynamic;
import java.util.ArrayList;
import java.util.function.Predicate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** The additional data of one block space. Immutable, so light and render threads can read it without locking. */
public final class PartCell {
	public static final PartCell EMPTY = new PartCell(List.of(), null, List.of());

	/** Parts that cannot be read, usually because their mod is missing, are kept as raw data. */
	private static final Codec<List<Either<Part, Dynamic<?>>>> ENTRIES_CODEC = Codec.either(Part.CODEC, Codec.PASSTHROUGH).listOf();
	public static final Codec<PartCell> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		ENTRIES_CODEC.fieldOf("parts").forGetter(PartCell::Entries),
		Part.CODEC.lenientOptionalFieldOf("main").forGetter(cell -> Optional.ofNullable(cell.m_main))
	).apply(instance, (entries, main) -> FromEntries(entries, main.orElse(null))));
	public static final StreamCodec<RegistryFriendlyByteBuf, PartCell> STREAM_CODEC = StreamCodec.composite(
		Part.STREAM_CODEC.apply(ByteBufCodecs.list()), PartCell::Parts,
		ByteBufCodecs.optional(Part.STREAM_CODEC), cell -> Optional.ofNullable(cell.m_main),
		(parts, main) -> new PartCell(parts, main.orElse(null), List.of())
	);

	private final List<Part> m_parts;
	private final @Nullable Part m_main;
	private final List<Dynamic<?>> m_unreadable;
	private final VoxelShape m_outline;
	private final VoxelShape m_collision;
	private final int m_lightEmission;

	/** Creates a cell and calculates what is needed often. */
	private PartCell(List<Part> parts, @Nullable Part main, List<Dynamic<?>> unreadable) {
		this.m_parts = List.copyOf(parts);
		this.m_main = main;
		this.m_unreadable = List.copyOf(unreadable);
		VoxelShape outlineUnion = Shapes.empty();
		VoxelShape collisionUnion = Shapes.empty();
		int brightest = 0;

		for (Part part : this.m_parts) {
			outlineUnion = Shapes.or(outlineUnion, part.Outline());
			collisionUnion = Shapes.or(collisionUnion, part.Collision());
			brightest = Math.max(brightest, part.state().getLightEmission());
		}

		this.m_outline = outlineUnion;
		this.m_collision = collisionUnion;
		this.m_lightEmission = brightest;
	}

	/** Creates a cell from saved entries and keeps the ones that cannot be read. */
	private static PartCell FromEntries(List<Either<Part, Dynamic<?>>> entries, @Nullable Part main) {
		List<Part> parts = new ArrayList<>();
		List<Dynamic<?>> unreadable = new ArrayList<>();
		int reserved = 0;
		for (Either<Part, Dynamic<?>> entry : entries) {
			entry.ifRight(unreadable::add);
			Part part = entry.left().orElse(null);
			if (part != null && (part.octants() & reserved) == 0) {
				parts.add(part);
				reserved |= part.octants();
			} else if (part != null) {
				// Something else was placed here while the mod of this part was missing.
				Part.CODEC.encodeStart(NbtOps.INSTANCE, part).result().ifPresent(tag -> unreadable.add(new Dynamic<>(NbtOps.INSTANCE, tag)));
			}
		}

		return new PartCell(parts, main, unreadable);
	}

	/** Returns everything that has to be saved. */
	private List<Either<Part, Dynamic<?>>> Entries() {
		return Stream.<Either<Part, Dynamic<?>>>concat(this.m_parts.stream().map(Either::left), this.m_unreadable.stream().map(Either::right)).toList();
	}

	/** Returns the light of the brightest part. */
	public int LightEmission() {
		return this.m_lightEmission;
	}

	/** Whether there is nothing to save. */
	public boolean IsEmpty() {
		return this.m_parts.isEmpty() && this.m_unreadable.isEmpty() && this.m_main == null;
	}

	/** Returns all parts without the main block. */
	public List<Part> Parts() {
		return this.m_parts;
	}

	/**
	 * Returns the place of the main block, or null if it stands at its normal position. It only counts while the main block is the same
	 * block as its state, whose properties may be outdated.
	 */
	public @Nullable Part Main() {
		return this.m_main;
	}

	/** Returns the distance of the main block from its normal position in sixteenths of a block. */
	public Vec3i MainShift() {
		return this.m_main == null ? Vec3i.ZERO : this.m_main.shift();
	}

	/** Returns the hitboxes of all parts. */
	public VoxelShape Outline() {
		return this.m_outline;
	}

	/** Returns the collision of all parts. */
	public VoxelShape Collision() {
		return this.m_collision;
	}

	/** Returns the part in the slot, or null. */
	public @Nullable Part PartIn(int slot) {
		for (Part part : this.m_parts) {
			if (part.Slot() == slot) {
				return part;
			}
		}

		return null;
	}

	/** Returns the state in the slot, or air if the slot is empty. */
	public BlockState StateIn(int slot) {
		Part part = this.PartIn(slot);
		return part == null ? Blocks.AIR.defaultBlockState() : part.state();
	}

	/** Returns a copy with the state of an existing part replaced. Air removes the part. The other parts stay where they are. */
	public PartCell WithState(int slot, BlockState state) {
		return this.WithParts(
			this.m_parts.stream().filter(part -> part.Slot() != slot || !state.isAir()).map(part -> part.Slot() == slot ? part.WithState(state) : part).toList()
		);
	}

	/** Returns a copy with other parts. */
	public PartCell WithParts(List<Part> newParts) {
		return new PartCell(newParts, this.m_main, this.m_unreadable);
	}

	/** Returns a copy with another place of the main block. */
	public PartCell WithMain(@Nullable Part newMain) {
		return new PartCell(this.m_parts, newMain, this.m_unreadable);
	}

	/** Returns a copy with only the matching parts. */
	public PartCell Filter(Predicate<Part> filter) {
		return this.WithParts(this.m_parts.stream().filter(filter).toList());
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof PartCell cell
			&& this.m_parts.equals(cell.m_parts)
			&& Objects.equals(this.m_main, cell.m_main)
			&& this.m_unreadable.equals(cell.m_unreadable);
	}

	@Override
	public int hashCode() {
		return 31 * (31 * this.m_parts.hashCode() + Objects.hashCode(this.m_main)) + this.m_unreadable.hashCode();
	}
}
