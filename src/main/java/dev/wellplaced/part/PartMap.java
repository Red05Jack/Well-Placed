package dev.wellplaced.part;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** The part cells of one chunk. Immutable: every change creates a new map. */
public final class PartMap {
	public static final PartMap EMPTY = new PartMap(new Long2ObjectOpenHashMap<>());

	private static final Codec<Entry> ENTRY_CODEC = RecordCodecBuilder.create(instance -> instance.group(
		BlockPos.CODEC.fieldOf("pos").forGetter(Entry::pos),
		PartCell.CODEC.fieldOf("cell").forGetter(Entry::cell)
	).apply(instance, Entry::new));
	private static final StreamCodec<RegistryFriendlyByteBuf, Entry> ENTRY_STREAM_CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, Entry::pos,
		PartCell.STREAM_CODEC, Entry::cell,
		Entry::new
	);
	public static final Codec<PartMap> CODEC = ENTRY_CODEC.listOf().xmap(PartMap::FromEntries, PartMap::Entries);
	public static final StreamCodec<RegistryFriendlyByteBuf, PartMap> STREAM_CODEC =
		ENTRY_STREAM_CODEC.apply(ByteBufCodecs.list()).map(PartMap::FromEntries, PartMap::Entries);

	private final Long2ObjectMap<PartCell> m_cells;
	private final List<BlockPos> m_tickingPositions;

	/** Creates a map and searches for cells that need random ticks. */
	private PartMap(Long2ObjectMap<PartCell> cells) {
		this(cells, cells.long2ObjectEntrySet().stream()
			.filter(entry -> IsTicking(entry.getValue()))
			.map(entry -> BlockPos.of(entry.getLongKey()))
			.toList());
	}

	/** Creates a map whose cells with random ticks are already known. */
	private PartMap(Long2ObjectMap<PartCell> cells, List<BlockPos> tickingPositions) {
		this.m_cells = cells;
		this.m_tickingPositions = tickingPositions;
	}

	/** Whether the cell has a part that needs random ticks. */
	private static boolean IsTicking(PartCell cell) {
		return cell.Parts().stream().anyMatch(part -> part.state().isRandomlyTicking());
	}

	/** Returns the positions of all cells with a part that needs random ticks. */
	public List<BlockPos> TickingPositions() {
		return this.m_tickingPositions;
	}

	/** Creates a map from saved entries. */
	private static PartMap FromEntries(List<Entry> entries) {
		Long2ObjectMap<PartCell> cells = new Long2ObjectOpenHashMap<>();
		entries.forEach(entry -> cells.put(entry.pos().asLong(), entry.cell()));
		return new PartMap(cells);
	}

	/** Returns the cells as entries for saving. */
	private List<Entry> Entries() {
		return this.m_cells.long2ObjectEntrySet().stream().map(entry -> new Entry(BlockPos.of(entry.getLongKey()), entry.getValue())).toList();
	}

	/** Whether there is no cell. */
	public boolean IsEmpty() {
		return this.m_cells.isEmpty();
	}

	/** Returns the cell, which is empty if there is no data. */
	public PartCell Get(long pos) {
		return this.m_cells.getOrDefault(pos, PartCell.EMPTY);
	}

	/** Visits all cells. */
	public void ForEach(BiConsumer<BlockPos, PartCell> consumer) {
		this.m_cells.long2ObjectEntrySet().forEach(entry -> consumer.accept(BlockPos.of(entry.getLongKey()), entry.getValue()));
	}

	/** Returns a copy with one cell replaced. An empty cell is removed. */
	public PartMap With(BlockPos pos, PartCell cell) {
		Long2ObjectMap<PartCell> updated = new Long2ObjectOpenHashMap<>(this.m_cells);
		if (cell.IsEmpty()) {
			updated.remove(pos.asLong());
		} else {
			updated.put(pos.asLong(), cell);
		}

		if (updated.isEmpty()) {
			return EMPTY;
		}

		// Searching the whole chunk after every change would make large edits slow.
		boolean canKeepTicks = !IsTicking(cell) && !IsTicking(this.Get(pos.asLong()));
		return canKeepTicks ? new PartMap(updated, this.m_tickingPositions) : new PartMap(updated);
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof PartMap map && this.m_cells.equals(map.m_cells);
	}

	@Override
	public int hashCode() {
		return this.m_cells.hashCode();
	}

	private record Entry(BlockPos pos, PartCell cell) {
	}
}
