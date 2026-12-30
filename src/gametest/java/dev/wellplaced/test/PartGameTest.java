package dev.wellplaced.test;

import dev.wellplaced.part.Part;
import dev.wellplaced.part.PartCell;
import dev.wellplaced.part.PartFocus;
import dev.wellplaced.part.PartHolder;
import dev.wellplaced.part.PartSlots;
import dev.wellplaced.part.PartStorage;
import dev.wellplaced.part.PartTargetHolder;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Server tests for two candles on the lower step of a real stair block. */
public class PartGameTest {
	private static final BlockPos STAIR = new BlockPos(3, 1, 3);
	/** The step of a north-facing stair is in the south. */
	private static final int WEST_SLOT = 6;
	private static final int EAST_SLOT = 7;
	private static final BlockState STAIR_STATE = Blocks.OAK_STAIRS.defaultBlockState();

	@GameTest
	public void placesTwoCandlesNextToTheStair(GameTestHelper helper) {
		ServerPlayer player = Prepare(helper);
		ItemStack candles = Hold(player, Items.CANDLE, 5);
		helper.assertTrue(Click(helper, player, WEST_SLOT).consumesAction(), "First candle was not placed");
		helper.assertTrue(Click(helper, player, EAST_SLOT).consumesAction(), "Second candle was not placed");
		helper.assertValueEqual(PartCount(helper), 2, "parts");
		helper.assertValueEqual(candles.getCount(), 3, "candles left in hand");
		helper.assertBlockState(STAIR, STAIR_STATE);

		helper.assertTrue(!Click(helper, player, WEST_SLOT).consumesAction(), "Occupied slot accepted a candle");
		helper.assertValueEqual(candles.getCount(), 3, "candles left after rejection");
		helper.assertBlockPresent(Blocks.AIR, STAIR.above());
		helper.succeed();
	}

	@GameTest
	public void rejectsTheUpperStep(GameTestHelper helper) {
		ServerPlayer player = Prepare(helper);
		Hold(player, Items.CANDLE, 5);
		Vec3 upperStep = Vec3.atLowerCornerOf(helper.absolutePos(STAIR)).add(0.25, 1.0, 0.25);
		Use(helper, player, new BlockHitResult(upperStep, Direction.UP, helper.absolutePos(STAIR), false));
		helper.assertValueEqual(PartCount(helper), 0, "parts");
		helper.assertBlockState(STAIR, STAIR_STATE);
		helper.succeed();
	}

	@GameTest
	public void keepsTheOriginalHitboxOfEachCandle(GameTestHelper helper) {
		ServerPlayer player = PlaceBoth(helper);
		BlockHitResult west = LookAt(helper, player, WEST_SLOT);
		BlockHitResult east = LookAt(helper, player, EAST_SLOT);
		BlockHitResult between = LookDown(helper, player, 0.5, 0.75);
		helper.assertValueEqual(PartSlots.PartSlotAt(helper.getLevel(), west), WEST_SLOT, "slot in the west");
		helper.assertValueEqual(PartSlots.PartSlotAt(helper.getLevel(), east), EAST_SLOT, "slot in the east");
		helper.assertValueEqual(PartSlots.PartSlotAt(helper.getLevel(), between), PartSlots.NONE, "slot between the candles");
		helper.assertValueEqual(LocalHeight(helper, west), 0.875, "top of the candle");
		helper.assertValueEqual(LocalHeight(helper, between), 0.5, "top of the step");

		BlockPos pos = helper.absolutePos(STAIR);
		double collisionHeight = helper.getLevel().getBlockState(pos)
			.getCollisionShape(helper.getLevel(), pos, CollisionContext.empty())
			.max(Direction.Axis.Y, PartAt(helper, WEST_SLOT).z, PartAt(helper, WEST_SLOT).x);
		helper.assertValueEqual(collisionHeight, 0.875, "collision height of the candle");
		helper.succeed();
	}

	@GameTest(padding = 16, maxTicks = 200)
	public void lightsOnlyTheTargetedCandle(GameTestHelper helper) {
		ServerPlayer player = PlaceBoth(helper);
		BlockPos above = helper.absolutePos(STAIR.above());
		int lightBefore = helper.getLevel().getBrightness(LightLayer.BLOCK, above);
		ItemStack lighter = Hold(player, Items.FLINT_AND_STEEL, 1);
		helper.assertTrue(Use(helper, player, LookAt(helper, player, WEST_SLOT)).consumesAction(), "Candle was not lit");
		helper.assertValueEqual(lighter.getDamageValue(), 1, "damage of the lighter");
		helper.assertTrue(IsLit(helper, WEST_SLOT), "Targeted candle is not lit");
		helper.assertTrue(!IsLit(helper, EAST_SLOT), "Other candle is lit");
		helper.assertBlockState(STAIR, STAIR_STATE);

		helper.startSequence()
			.thenWaitUntil(() -> {
				helper.assertValueEqual(helper.getLevel().getBrightness(LightLayer.BLOCK, helper.absolutePos(STAIR)), 3, "light at the candle");
				helper.assertValueEqual(helper.getLevel().getBrightness(LightLayer.BLOCK, above), 2, "light above the candle");
			})
			.thenExecute(() -> {
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				Use(helper, player, LookAt(helper, player, WEST_SLOT));
				helper.assertTrue(!IsLit(helper, WEST_SLOT), "Candle was not extinguished by hand");
			})
			.thenWaitUntil(() -> helper.assertValueEqual(helper.getLevel().getBrightness(LightLayer.BLOCK, above), lightBefore, "light afterwards"))
			.thenSucceed();
	}

	@GameTest(maxTicks = 60)
	public void minesOneCandleInSurvival(GameTestHelper helper) {
		ServerPlayer player = PlaceBoth(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		BlockPos pos = helper.absolutePos(STAIR);
		int maxY = helper.getLevel().getMaxY();
		((PartTargetHolder) player.gameMode).wellplaced$setTarget(pos, WEST_SLOT);
		player.gameMode.handleBlockBreakAction(pos, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, Direction.UP, maxY, 1);
		helper.assertValueEqual(PartCount(helper), 2, "parts right after the start");
		for (int tick = 0; tick < 10; tick++) {
			player.gameMode.tick();
		}

		player.gameMode.handleBlockBreakAction(pos, ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, Direction.UP, maxY, 2);
		helper.assertValueEqual(PartCount(helper), 1, "parts after mining");
		helper.assertTrue(PartStorage.State(helper.getLevel(), pos, EAST_SLOT).is(Blocks.CANDLE), "The wrong candle was mined");
		helper.assertBlockState(STAIR, STAIR_STATE);
		helper.assertItemEntityCountIs(Items.CANDLE, STAIR, 2.0, 1);
		helper.assertItemEntityNotPresent(Items.OAK_STAIRS);
		helper.succeed();
	}

	@GameTest
	public void ignoresMiningOfAMissingPart(GameTestHelper helper) {
		ServerPlayer player = PlaceBoth(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		BlockPos pos = helper.absolutePos(STAIR);
		PartStorage.SetState(helper.getLevel(), pos, WEST_SLOT, Blocks.AIR.defaultBlockState());
		((PartTargetHolder) player.gameMode).wellplaced$setTarget(pos, WEST_SLOT);
		player.gameMode.handleBlockBreakAction(
			pos, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, Direction.UP, helper.getLevel().getMaxY(), 1
		);
		for (int tick = 0; tick < 100; tick++) {
			player.gameMode.tick();
		}

		helper.assertBlockState(STAIR, STAIR_STATE);
		helper.assertValueEqual(PartCount(helper), 1, "parts");
		helper.succeed();
	}

	@GameTest
	public void stacksCandlesLikeVanilla(GameTestHelper helper) {
		ServerPlayer player = PlaceBoth(helper);
		Hold(player, Items.CANDLE, 5);
		Use(helper, player, LookAt(helper, player, WEST_SLOT));
		helper.assertValueEqual(Part(helper, WEST_SLOT).getValue(CandleBlock.CANDLES), 2, "candles in the west");
		helper.assertValueEqual(Part(helper, EAST_SLOT).getValue(CandleBlock.CANDLES), 1, "candles in the east");
		helper.assertValueEqual(PartCount(helper), 2, "parts");
		helper.succeed();
	}

	@GameTest
	public void eightCandlesFitOnOneStep(GameTestHelper helper) {
		ServerPlayer player = PlaceBoth(helper);
		ItemStack candles = Hold(player, Items.CANDLE, 7);
		for (int count = 0; count < 3; count++) {
			helper.assertTrue(Use(helper, player, LookAt(helper, player, WEST_SLOT)).consumesAction(), "A candle in the west was rejected");
			helper.assertTrue(Use(helper, player, LookAt(helper, player, EAST_SLOT)).consumesAction(), "A candle in the east was rejected");
		}

		helper.assertValueEqual(Part(helper, WEST_SLOT).getValue(CandleBlock.CANDLES), 4, "candles in the west");
		helper.assertValueEqual(Part(helper, EAST_SLOT).getValue(CandleBlock.CANDLES), 4, "candles in the east");
		helper.assertTrue(!Use(helper, player, LookAt(helper, player, WEST_SLOT)).consumesAction(), "A ninth candle was accepted");
		helper.assertValueEqual(candles.getCount(), 1, "candles left");
		helper.assertBlockPresent(Blocks.AIR, STAIR.above());
		helper.destroyBlock(STAIR);
		helper.assertItemEntityCountIs(Items.CANDLE, STAIR, 2.0, 8);
		helper.succeed();
	}

	@GameTest
	public void nothingIsPlacedIntoAnEntity(GameTestHelper helper) {
		ServerPlayer player = Prepare(helper);
		Hold(player, Items.CANDLE, 1);
		ArmorStand stand = helper.spawn(EntityTypes.ARMOR_STAND, new Vec3(STAIR.getX() + 0.5, STAIR.getY() + 0.5, STAIR.getZ() + 0.75));
		helper.assertTrue(!Click(helper, player, WEST_SLOT).consumesAction(), "The candle was placed into an entity");
		stand.discard();
		helper.spawn(EntityTypes.ARMOR_STAND, new Vec3(STAIR.getX() + 0.5, STAIR.getY() + 1.0, STAIR.getZ() + 0.75));
		helper.assertTrue(Click(helper, player, WEST_SLOT).consumesAction(), "The candle was rejected although the entity is above it");
		helper.succeed();
	}

	@GameTest(padding = 16)
	public void neverLosesOrDuplicatesCandles(GameTestHelper helper) {
		ServerPlayer player = Prepare(helper);
		BlockPos pos = helper.absolutePos(STAIR);
		RandomSource random = RandomSource.create(42L);
		ItemStack candles = Hold(player, Items.CANDLE, 64);
		for (int step = 0; step < 300 && candles.getCount() > 1; step++) {
			List<Part> parts = PartStorage.Cell(helper.getLevel(), pos).Parts();
			if (parts.isEmpty() || random.nextInt(3) > 0) {
				Click(helper, player, random.nextBoolean() ? WEST_SLOT : EAST_SLOT);
			} else {
				int slot = parts.get(random.nextInt(parts.size())).Slot();
				if (random.nextBoolean()) {
					Use(helper, player, LookAt(helper, player, slot));
				} else {
					PartFocus.Run(helper.getLevel(), pos, slot, () -> player.gameMode.destroyBlock(pos));
				}
			}

			int placed = PartStorage.Cell(helper.getLevel(), pos).Parts().stream().mapToInt(part -> part.state().getValue(CandleBlock.CANDLES)).sum();
			int dropped = helper.getEntities(EntityTypes.ITEM).stream().mapToInt(entity -> entity.getItem().getCount()).sum();
			helper.assertValueEqual(candles.getCount() + placed + dropped, 64, "candles after step " + step);
		}

		helper.assertTrue(candles.getCount() < 40, "Too few candles were placed for a useful test");
		helper.assertBlockState(STAIR, STAIR_STATE);
		helper.succeed();
	}

	@GameTest
	public void dropsAllCandlesWithTheStair(GameTestHelper helper) {
		ServerPlayer player = PlaceBoth(helper);
		Hold(player, Items.CANDLE, 5);
		Use(helper, player, LookAt(helper, player, WEST_SLOT));
		helper.destroyBlock(STAIR);
		helper.assertValueEqual(PartCount(helper), 0, "parts");
		helper.assertItemEntityCountIs(Items.CANDLE, STAIR, 2.0, 3);
		helper.succeed();
	}

	@GameTest
	public void keepsTheStairUnchangedAfterAnException(GameTestHelper helper) {
		PlaceBoth(helper);
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(STAIR);
		boolean isThrown = false;
		try {
			PartFocus.Run(level, pos, WEST_SLOT, () -> {
				helper.assertTrue(level.getBlockState(pos).is(Blocks.CANDLE), "The part is not in focus");
				level.setBlockAndUpdate(pos, level.getBlockState(pos).setValue(CandleBlock.LIT, true));
				throw new IllegalStateException("Expected by the test");
			});
		} catch (IllegalStateException e) {
			isThrown = true;
		}

		helper.assertTrue(isThrown, "The exception was swallowed");
		helper.assertBlockState(STAIR, STAIR_STATE);
		helper.assertTrue(PartFocus.Active(level) == null, "The focus is still active");
		helper.succeed();
	}

	@GameTest
	public void neighborUpdatesReachTheStair(GameTestHelper helper) {
		PlaceBoth(helper);
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(STAIR);
		BlockState turned = STAIR_STATE.setValue(StairBlock.FACING, Direction.WEST);
		PartFocus.Run(level, pos, WEST_SLOT, () -> level.setBlockAndUpdate(pos.north(), turned));
		helper.assertTrue(level.getBlockState(pos).getValue(StairBlock.SHAPE) != StairsShape.STRAIGHT, "The stair missed the update of its neighbor");
		helper.succeed();
	}

	@GameTest
	public void packetsNeverShowAPartAsMainBlock(GameTestHelper helper) {
		PlaceBoth(helper);
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(STAIR);
		PartFocus.Run(level, pos, WEST_SLOT, () -> {
			helper.assertValueEqual(new ClientboundBlockUpdatePacket(level, pos).getBlockState(), STAIR_STATE, "state in the packet");
			helper.assertValueEqual(new ClientboundBlockUpdatePacket(pos, level.getBlockState(pos)).getBlockState(), STAIR_STATE, "given state");
		});
		helper.succeed();
	}

	@GameTest
	public void survivesSavingAndLoading(GameTestHelper helper) {
		PlaceBoth(helper);
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(STAIR);
		BlockState lit = Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.LIT, true).setValue(CandleBlock.CANDLES, 3);
		PartStorage.SetState(level, pos, EAST_SLOT, lit);
		LevelChunk chunk = level.getChunkAt(pos);
		CompoundTag saved = SerializableChunkData.copyOf(level, chunk).write();
		ProtoChunk loaded = SerializableChunkData.parse(level, level.palettedContainerFactory(), saved)
			.read(level, level.getPoiManager(), new RegionStorageInfo("test", level.dimension(), "chunk"), chunk.getPos());
		PartCell cell = ((PartHolder) loaded).wellplaced$parts().Get(pos.asLong());
		helper.assertTrue(!cell.IsEmpty(), "The parts were not saved");
		helper.assertValueEqual(cell, PartStorage.Cell(level, pos), "loaded parts");
		helper.assertValueEqual(loaded.getBlockState(pos), STAIR_STATE, "loaded main block");
		helper.succeed();
	}

	private static ServerPlayer Prepare(GameTestHelper helper) {
		helper.setBlock(STAIR, STAIR_STATE);
		ServerPlayer player = TestPlayers.Create(helper);
		Vec3 position = Vec3.atBottomCenterOf(helper.absolutePos(STAIR.south(2)));
		player.setPos(position);
		player.setOnGround(true);
		return player;
	}

	private static ServerPlayer PlaceBoth(GameTestHelper helper) {
		ServerPlayer player = Prepare(helper);
		Hold(player, Items.CANDLE, 2);
		Click(helper, player, WEST_SLOT);
		Click(helper, player, EAST_SLOT);
		helper.assertValueEqual(PartCount(helper), 2, "prepared parts");
		return player;
	}

	private static ItemStack Hold(ServerPlayer player, Item item, int count) {
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, count));
		return player.getMainHandItem();
	}

	private static InteractionResult Click(GameTestHelper helper, ServerPlayer player, int slot) {
		BlockPos pos = helper.absolutePos(STAIR);
		Vec3 location = Vec3.atLowerCornerOf(pos).add(slot == WEST_SLOT ? 0.25 : 0.75, 0.5, 0.75);
		return Use(helper, player, new BlockHitResult(location, Direction.UP, pos, false));
	}

	private static InteractionResult Use(GameTestHelper helper, ServerPlayer player, BlockHitResult hit) {
		return player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
	}

	private static BlockHitResult LookDown(GameTestHelper helper, ServerPlayer player, double x, double z) {
		Vec3 corner = Vec3.atLowerCornerOf(helper.absolutePos(STAIR));
		return helper.getLevel().clip(
			new ClipContext(corner.add(x, 1.9, z), corner.add(x, 0.1, z), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player)
		);
	}

	private static BlockHitResult LookAt(GameTestHelper helper, ServerPlayer player, int slot) {
		Vec3 center = PartAt(helper, slot);
		return LookDown(helper, player, center.x, center.z);
	}

	/** The middle of the part within the block space. */
	private static Vec3 PartAt(GameTestHelper helper, int slot) {
		return PartStorage.Cell(helper.getLevel(), helper.absolutePos(STAIR)).PartIn(slot).Bounds().getCenter();
	}

	private static double LocalHeight(GameTestHelper helper, BlockHitResult hit) {
		return Math.round((hit.getLocation().y - helper.absolutePos(STAIR).getY()) * 10000.0) / 10000.0;
	}

	private static BlockState Part(GameTestHelper helper, int slot) {
		return PartStorage.State(helper.getLevel(), helper.absolutePos(STAIR), slot);
	}

	private static boolean IsLit(GameTestHelper helper, int slot) {
		return Part(helper, slot).getValue(CandleBlock.LIT);
	}

	private static int PartCount(GameTestHelper helper) {
		return PartStorage.Cell(helper.getLevel(), helper.absolutePos(STAIR)).Parts().size();
	}
}
