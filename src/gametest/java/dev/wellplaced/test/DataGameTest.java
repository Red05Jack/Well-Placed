package dev.wellplaced.test;

import com.mojang.serialization.DynamicOps;
import dev.wellplaced.net.CellUpdatePayload;
import dev.wellplaced.part.ChunkParts;
import dev.wellplaced.part.Octants;
import dev.wellplaced.part.Part;
import dev.wellplaced.part.PartCell;
import dev.wellplaced.part.PartMap;
import dev.wellplaced.part.PartStorage;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.chunk.LevelChunk;

/** Covers saving, unreadable data, and the size of updates. */
public class DataGameTest {
	private static final BlockPos STAIR = new BlockPos(3, 1, 3);
	private static final Part WEST = new Part(1 << 6, Direction.DOWN, new Vec3i(-4, 8, 4), Blocks.CANDLE.defaultBlockState());
	private static final Part EAST = new Part(1 << 7, Direction.DOWN, new Vec3i(3, 8, 5), Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 4));
	private static final PartCell CELL = PartCell.EMPTY.WithParts(List.of(WEST, EAST)).WithMain(
		new Part(Octants.ALL, Direction.DOWN, new Vec3i(0, -8, 0), Blocks.STONE.defaultBlockState())
	);

	@GameTest
	public void savesEverything(GameTestHelper helper) {
		helper.assertValueEqual(Read(helper, Write(helper, CELL)), CELL, "cell after loading");
		helper.succeed();
	}

	@GameTest
	public void keepsBlocksOfMissingMods(GameTestHelper helper) {
		CompoundTag saved = (CompoundTag) Write(helper, CELL);
		CompoundTag missing = saved.getListOrEmpty("parts").getCompoundOrEmpty(0);
		CompoundTag missingState = new CompoundTag();
		missingState.putString("id", "missing_mod:lamp");
		missing.put("state", missingState);

		PartCell loaded = Read(helper, saved);
		helper.assertValueEqual(loaded.Parts(), List.of(EAST), "readable parts");
		CompoundTag savedAgain = (CompoundTag) Write(helper, loaded.WithState(EAST.Slot(), Blocks.AIR.defaultBlockState()));
		helper.assertValueEqual(savedAgain.getListOrEmpty("parts").getFirst(), (Tag) missing, "data of the missing mod");
		helper.succeed();
	}

	@GameTest
	public void keepsBothPartsWhenAMissingModReturns(GameTestHelper helper) {
		CompoundTag saved = (CompoundTag) Write(helper, PartCell.EMPTY.WithParts(List.of(WEST, WEST)));
		PartCell loaded = Read(helper, saved);
		helper.assertValueEqual(loaded.Parts(), List.of(WEST), "readable parts");
		helper.assertValueEqual(Write(helper, loaded), saved, "saved again");
		helper.succeed();
	}

	@GameTest
	public void directChangesOfTheChunkLeaveNothingBehind(GameTestHelper helper) {
		SharedSpace space = new SharedSpace(helper);
		BlockPos pos = helper.absolutePos(STAIR);
		LevelChunk chunk = helper.getLevel().getChunkAt(pos);
		helper.setBlock(STAIR.below(), Blocks.STONE);
		for (Block block : List.of(Blocks.AIR, Blocks.STONE)) {
			space.Clear(STAIR);
			space.MustPut(Items.CANDLE, STAIR.below(), Direction.UP, 0.2, 0.2);
			space.MustPut(Items.CANDLE, STAIR.below(), Direction.UP, 0.8, 0.8);
			chunk.setBlockState(pos, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.LIT, true), Block.UPDATE_CLIENTS);
			helper.assertValueEqual(space.Cell(STAIR).Parts().size(), 1, "parts of the same block");
			chunk.setBlockState(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS);
			helper.assertTrue(space.Cell(STAIR).IsEmpty(), "Data remains next to " + block);
		}

		space.AssertDropped(0);
		helper.succeed();
	}

	@GameTest
	public void laterChangesDoNotReplaceTheChunkData(GameTestHelper helper) {
		helper.setBlock(STAIR, Blocks.OAK_STAIRS);
		BlockPos pos = helper.absolutePos(STAIR);
		PartStorage.SetCell(helper.getLevel(), pos, PartCell.EMPTY.WithParts(List.of(WEST)));
		LevelChunk chunk = helper.getLevel().getChunkAt(pos);
		ChunkParts attached = chunk.getAttached(PartStorage.TYPE);
		PartMap before = attached.Map();
		PartStorage.SetCell(helper.getLevel(), pos, CELL);
		helper.assertTrue(chunk.getAttached(PartStorage.TYPE) == attached, "The whole chunk was sent again");
		helper.assertTrue(chunk.isUnsaved(), "The chunk will not be saved");
		helper.assertValueEqual(attached.Map().Get(pos.asLong()), CELL, "attached cell");
		helper.assertValueEqual(PartStorage.Cell(helper.getLevel(), pos), CELL, "visible cell");
		helper.assertTrue(before.Get(pos.asLong()).Parts().size() == 1, "The old map was changed");
		helper.succeed();
	}

	@GameTest
	public void updatesAreSmall(GameTestHelper helper) {
		RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
		CellUpdatePayload.STREAM_CODEC.encode(buffer, new CellUpdatePayload(STAIR, CELL));
		int size = buffer.readableBytes();
		helper.assertTrue(size <= 40, "An update with two parts and a moved main block needs " + size + " bytes");
		helper.assertValueEqual(CellUpdatePayload.STREAM_CODEC.decode(buffer).cell(), CELL, "received cell");
		helper.succeed();
	}

	@GameTest
	public void slotIsTheLowestOctant(GameTestHelper helper) {
		helper.assertValueEqual(new Part(0b10100000, Direction.DOWN, Vec3i.ZERO, WEST.state()).Slot(), 5, "slot");
		helper.assertValueEqual(Octants.ALL, 255, "all octants");
		helper.succeed();
	}

	private static Tag Write(GameTestHelper helper, PartCell cell) {
		return PartCell.CODEC.encodeStart(Ops(helper), cell).getOrThrow();
	}

	private static PartCell Read(GameTestHelper helper, Tag tag) {
		return PartCell.CODEC.parse(Ops(helper), tag).getOrThrow();
	}

	private static DynamicOps<Tag> Ops(GameTestHelper helper) {
		return helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
	}
}
