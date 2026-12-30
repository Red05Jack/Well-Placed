package dev.wellplaced.part;

import dev.wellplaced.net.CellUpdatePayload;
import dev.wellplaced.WellPlaced;
import java.util.List;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** Reads and writes the parts that are attached to chunks. */
public final class PartStorage {
	public static final AttachmentType<ChunkParts> TYPE = AttachmentRegistry.create(
		WellPlaced.Id("parts"),
		builder -> builder.persistent(ChunkParts.CODEC).syncWith(ChunkParts.STREAM_CODEC, AttachmentSyncPredicate.all())
	);

	private PartStorage() {
	}

	/** Loads this class, which registers the attachment type. */
	public static void Register() {
	}

	/** Returns the data at the position, which is empty if there is none. Never loads a chunk. */
	public static PartCell Cell(Level level, BlockPos pos) {
		LevelChunk chunk = LoadedChunk(level, pos);
		return chunk == null ? PartCell.EMPTY : ((PartHolder) chunk).wellplaced$parts().Get(pos.asLong());
	}

	/** Returns all data of the chunk at the position. Never loads a chunk. */
	public static PartMap Map(Level level, BlockPos pos) {
		LevelChunk chunk = LoadedChunk(level, pos);
		return chunk == null ? PartMap.EMPTY : ((PartHolder) chunk).wellplaced$parts();
	}

	/** Returns the main block, even if a part is in focus. Never loads a chunk. */
	public static BlockState MainBlock(Level level, BlockPos pos) {
		LevelChunk chunk = LoadedChunk(level, pos);
		return chunk == null || level.isOutsideBuildHeight(pos) ? Blocks.AIR.defaultBlockState() : chunk.getBlockState(pos);
	}

	/** Returns the main block with its place, or null if it is not a small block. */
	public static @Nullable Part MainPart(Level level, BlockPos pos) {
		return MainPart(level, pos, Cell(level, pos));
	}

	/** Returns the main block with its place in the given cell, or null if it is not a small block. */
	public static @Nullable Part MainPart(Level level, BlockPos pos, PartCell cell) {
		BlockState state = MainBlock(level, pos);
		if (!SmallBlocks.CanShare(state)) {
			return null;
		}

		Part main = cell.Main();
		return main != null && main.state().is(state.getBlock()) ? main.WithState(state) : new Part(0, SmallBlocks.Support(state), Vec3i.ZERO, state);
	}

	/**
	 * Returns the main block with its place, or null if it stands at its normal position. Small blocks always have a place.
	 *
	 * @param state the state of the main block, which may not be in the level yet
	 */
	public static @Nullable Part PlacedMain(Level level, BlockPos pos, BlockState state) {
		if (SmallBlocks.CanShare(state)) {
			return state.is(MainBlock(level, pos).getBlock()) ? MainPart(level, pos) : null;
		}

		Part main = Cell(level, pos).Main();
		if (main != null && main.state().is(state.getBlock())) {
			return main.WithState(state);
		}

		Seat seat = Seat.Active(level);
		// The placed block already reacts to its neighbors before its height is stored.
		boolean isPending = seat != null && (pos.equals(seat.pos()) || !MainBlock(level, pos).is(state.getBlock()));
		return isPending ? seat.PlaceOf(pos, state) : null;
	}

	/** Returns the main block, if it is small, and all parts. */
	public static List<Part> Items(Level level, BlockPos pos) {
		PartCell cell = Cell(level, pos);
		Part main = MainPart(level, pos, cell);
		return main == null ? cell.Parts() : Stream.concat(Stream.of(main), cell.Parts().stream()).toList();
	}

	/** Returns the state of the part in the slot, or air. */
	public static BlockState State(Level level, BlockPos pos, int slot) {
		return Cell(level, pos).StateIn(slot);
	}

	/** Changes the state of an existing part on the server. Air removes the part. */
	public static void SetState(ServerLevel level, BlockPos pos, int slot, BlockState state) {
		SetCell(level, pos, Cell(level, pos).WithState(slot, state));
	}

	/** Changes the data of one block space. The server tells the players who see it. A client only changes its own view. */
	public static void SetCell(Level level, BlockPos pos, PartCell cell) {
		LevelChunk chunk = level.getChunkAt(pos);
		PartHolder holder = (PartHolder) chunk;
		PartMap oldMap = holder.wellplaced$parts();
		if (oldMap.Get(pos.asLong()).equals(cell)) {
			return;
		}

		if (!(level instanceof ServerLevel serverLevel)) {
			holder.wellplaced$showCell(pos.immutable(), cell);
			return;
		}

		PartMap newMap = oldMap.With(pos, cell);
		ChunkParts attached = chunk.getAttached(TYPE);
		if (attached == null || newMap.IsEmpty()) {
			chunk.setAttached(TYPE, newMap.IsEmpty() ? null : new ChunkParts(newMap));
			return;
		}

		attached.Set(newMap);
		chunk.markUnsaved();
		holder.wellplaced$showCell(pos.immutable(), cell);
		CellUpdatePayload payload = new CellUpdatePayload(pos.immutable(), cell);
		PlayerLookup.tracking(serverLevel, pos).stream()
			.filter(player -> ServerPlayNetworking.canSend(player, CellUpdatePayload.TYPE))
			.forEach(player -> ServerPlayNetworking.send(player, payload));
	}

	/** Returns the chunk at the position if it is loaded. */
	private static @Nullable LevelChunk LoadedChunk(Level level, BlockPos pos) {
		return level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
	}
}
