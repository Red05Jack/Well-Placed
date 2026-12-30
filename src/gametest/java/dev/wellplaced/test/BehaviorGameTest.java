package dev.wellplaced.test;

import dev.wellplaced.part.PartTargetHolder;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ServerboundPickItemFromBlockPacket;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Covers that a block behaves the same as main block and as part: redstone, ticks, growth, water, explosions, and pistons. */
public class BehaviorGameTest {
	private static final BlockPos SUPPORT = new BlockPos(3, 3, 3);
	private static final BlockPos TOP = SUPPORT.above();
	private static final BlockPos LAMP = TOP.east();
	private static final Block RED_CANDLE = Blocks.DYED_CANDLE.pick(DyeColor.RED);

	@GameTest(maxTicks = 80)
	public void aButtonWorksAsPart(GameTestHelper helper) {
		ButtonWorks(helper, Pair(helper, Blocks.STONE, Items.CANDLE, Items.STONE_BUTTON));
	}

	@GameTest(maxTicks = 80)
	public void aButtonWorksAsMainBlock(GameTestHelper helper) {
		ButtonWorks(helper, Pair(helper, Blocks.STONE, Items.STONE_BUTTON, Items.CANDLE));
	}

	private static void ButtonWorks(GameTestHelper helper, SharedSpace space) {
		helper.setBlock(LAMP, Blocks.REDSTONE_LAMP);
		helper.setBlock(SUPPORT.below(), Blocks.REDSTONE_LAMP);
		helper.assertTrue(space.Use(TOP, Blocks.STONE_BUTTON).consumesAction(), "The button was not pressed");
		AssertLamp(helper, LAMP, true);
		AssertLamp(helper, SUPPORT.below(), true);
		helper.runAfterDelay(15, () -> AssertLamp(helper, LAMP, true));
		helper.runAfterDelay(30, () -> {
			helper.assertTrue(!space.State(TOP, Blocks.STONE_BUTTON).getValue(BlockStateProperties.POWERED), "The button is still pressed");
			AssertLamp(helper, LAMP, false);
			AssertLamp(helper, SUPPORT.below(), false);
			space.AssertCount(TOP, 2, "blocks");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 80)
	public void everyButtonHasItsOwnTime(GameTestHelper helper) {
		SharedSpace space = Pair(helper, Blocks.STONE, Items.STONE_BUTTON, Items.STONE_BUTTON);
		helper.assertTrue(space.ClickItem(TOP, Blocks.STONE_BUTTON, Direction.UP).consumesAction(), "The first button was not pressed");
		helper.runAfterDelay(10, () -> {
			Vec3 second = space.Cell(TOP).Parts().getFirst().Bounds().getCenter();
			space.Player().setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			helper.assertTrue(space.ClickAt(TOP, Direction.UP, second).consumesAction(), "The second button was not pressed");
		});
		helper.runAfterDelay(25, () -> {
			helper.assertTrue(!space.Main(TOP).getValue(ButtonBlock.POWERED), "The first button is still pressed");
			helper.assertTrue(space.Cell(TOP).Parts().getFirst().state().getValue(ButtonBlock.POWERED), "The second button was released too early");
		});
		helper.runAfterDelay(35, () -> {
			helper.assertTrue(!space.Cell(TOP).Parts().getFirst().state().getValue(ButtonBlock.POWERED), "The second button is still pressed");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 60)
	public void leversPowerWireAndKeepPoweringIt(GameTestHelper helper) {
		SharedSpace space = Pair(helper, Blocks.STONE, Items.CANDLE, Items.LEVER);
		helper.setBlock(LAMP.below(), Blocks.STONE);
		helper.setBlock(LAMP, Blocks.REDSTONE_WIRE);
		helper.assertTrue(space.Use(TOP, Blocks.LEVER).consumesAction(), "The lever was not switched");
		helper.assertTrue(space.State(TOP, Blocks.LEVER).getValue(LeverBlock.POWERED), "The lever is off");
		helper.assertBlockProperty(LAMP, RedstoneWireBlock.POWER, 15);
		helper.assertTrue(helper.getBlockState(LAMP).getValue(RedstoneWireBlock.WEST).isConnected(), "The wire does not connect to the lever");
		space.Mine(TOP, Blocks.CANDLE);
		helper.assertBlockPresent(Blocks.LEVER, TOP);
		helper.assertBlockProperty(LAMP, RedstoneWireBlock.POWER, 15);
		space.Mine(TOP, Blocks.LEVER);
		helper.assertBlockProperty(LAMP, RedstoneWireBlock.POWER, 0);
		helper.succeed();
	}

	@GameTest(maxTicks = 60)
	public void aRedstoneTorchReactsAsPart(GameTestHelper helper) {
		helper.setBlock(LAMP, Blocks.REDSTONE_LAMP);
		SharedSpace space = Pair(helper, Blocks.STONE, Items.CANDLE, Items.REDSTONE_TORCH);
		AssertLamp(helper, LAMP, true);
		helper.setBlock(SUPPORT, Blocks.REDSTONE_BLOCK);
		helper.runAfterDelay(10, () -> {
			helper.assertTrue(!space.State(TOP, Blocks.REDSTONE_TORCH).getValue(RedstoneTorchBlock.LIT), "The torch is still lit");
			AssertLamp(helper, LAMP, false);
			helper.setBlock(SUPPORT, Blocks.STONE);
		});
		helper.runAfterDelay(25, () -> {
			helper.assertTrue(space.State(TOP, Blocks.REDSTONE_TORCH).getValue(RedstoneTorchBlock.LIT), "The torch stays off");
			AssertLamp(helper, LAMP, true);
			helper.succeed();
		});
	}

	@GameTest(padding = 16, maxTicks = 200)
	public void aTorchLightsAsPart(GameTestHelper helper) {
		SharedSpace space = Pair(helper, Blocks.STONE, Items.FLOWER_POT, Items.TORCH);
		BlockPos pos = helper.absolutePos(TOP);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(helper.getLevel().getBrightness(LightLayer.BLOCK, pos), 14, "light of the torch"))
			.thenExecute(() -> space.Mine(TOP, Blocks.FLOWER_POT))
			.thenIdle(10)
			.thenWaitUntil(() -> helper.assertValueEqual(helper.getLevel().getBrightness(LightLayer.BLOCK, pos), 14, "light after the change"))
			.thenExecute(() -> space.Mine(TOP, Blocks.TORCH))
			.thenWaitUntil(() -> helper.assertValueEqual(helper.getLevel().getBrightness(LightLayer.BLOCK, pos), 0, "light at the end"))
			.thenSucceed();
	}

	@GameTest(maxTicks = 100)
	public void copperWeathersAsPart(GameTestHelper helper) {
		Block fresh = Blocks.COPPER_LANTERN.weathering().unaffected();
		SharedSpace space = Pair(helper, Blocks.STONE, Items.CANDLE, fresh.asItem());
		helper.assertTrue(space.IsPart(TOP, fresh), "The lantern is not a part");
		LevelChunk chunk = helper.getLevel().getChunkAt(helper.absolutePos(TOP));
		for (int round = 0; round < 40000 && space.IsPart(TOP, fresh); round++) {
			helper.getLevel().tickChunk(chunk, 100);
		}

		helper.assertTrue(!space.IsPart(TOP, fresh), "The lantern never weathered");
		space.AssertCount(TOP, 2, "blocks");
		helper.assertBlockPresent(Blocks.CANDLE, TOP);
		helper.succeed();
	}

	@GameTest(padding = 24, skyAccess = true)
	public void aSaplingGrowsAsPart(GameTestHelper helper) {
		SaplingGrows(helper, Pair(helper, Blocks.GRASS_BLOCK, Items.CANDLE, Items.OAK_SAPLING));
	}

	@GameTest(padding = 24, skyAccess = true)
	public void aSaplingGrowsAsMainBlock(GameTestHelper helper) {
		SaplingGrows(helper, Pair(helper, Blocks.GRASS_BLOCK, Items.OAK_SAPLING, Items.CANDLE));
	}

	private static void SaplingGrows(GameTestHelper helper, SharedSpace space) {
		for (int attempt = 0; attempt < 400 && !helper.getBlockState(TOP).is(Blocks.OAK_LOG); attempt++) {
			space.Hold(Items.BONE_MEAL, 64);
			space.ClickItem(TOP, Blocks.OAK_SAPLING, Direction.UP);
			boolean isGrown = helper.getBlockState(TOP).is(Blocks.OAK_LOG);
			helper.assertTrue(isGrown || space.Items(TOP).size() == 2, "Something got lost while growing: " + space.Items(TOP));
		}

		helper.assertBlockPresent(Blocks.OAK_LOG, TOP);
		helper.assertTrue(space.Cell(TOP).IsEmpty(), "Something is left inside the trunk");
		helper.assertItemEntityCountIs(Items.CANDLE, TOP, 3.0, 1);
		helper.succeed();
	}

	@GameTest
	public void aBlockedSaplingStays(GameTestHelper helper) {
		SharedSpace space = Pair(helper, Blocks.GRASS_BLOCK, Items.OAK_SAPLING, Items.CANDLE);
		helper.setBlock(TOP.above(2), Blocks.STONE);
		for (int attempt = 0; attempt < 30; attempt++) {
			space.Hold(Items.BONE_MEAL, 64);
			space.ClickItem(TOP, Blocks.OAK_SAPLING, Direction.UP);
		}

		space.AssertCount(TOP, 2, "blocks");
		helper.assertBlockPresent(Blocks.OAK_SAPLING, TOP);
		helper.assertTrue(helper.getBlockState(TOP).getValue(SaplingBlock.STAGE) == 1, "The bone meal had no effect");
		helper.succeed();
	}

	@GameTest
	public void waterReachesAllCandles(GameTestHelper helper) {
		SharedSpace space = Pair(helper, Blocks.STONE, Items.CANDLE, RED_CANDLE.asItem());
		for (Block candle : List.of(Blocks.CANDLE, RED_CANDLE)) {
			space.Hold(Items.FLINT_AND_STEEL, 1);
			space.ClickItem(TOP, candle, Direction.UP);
			helper.assertTrue(space.State(TOP, candle).getValue(CandleBlock.LIT), "Not lit: " + candle);
		}

		Pour(helper, Items.WATER_BUCKET);
		for (Block candle : List.of(Blocks.CANDLE, RED_CANDLE)) {
			helper.assertTrue(space.State(TOP, candle).getValue(CandleBlock.WATERLOGGED), "Dry: " + candle);
			helper.assertTrue(!space.State(TOP, candle).getValue(CandleBlock.LIT), "Burns in water: " + candle);
		}

		helper.assertTrue(!space.Put(Items.TORCH, SUPPORT, Direction.UP, 0.9, 0.1).consumesAction(), "A torch was placed in water");
		space.Mine(TOP, Blocks.CANDLE);
		helper.assertBlockPresent(RED_CANDLE, TOP);
		helper.assertTrue(space.Main(TOP).getValue(CandleBlock.WATERLOGGED), "The water is gone");
		space.Mine(TOP, RED_CANDLE);
		helper.assertBlockPresent(Blocks.WATER, TOP);
		space.AssertDropped(2);
		helper.succeed();
	}

	@GameTest
	public void waterExtinguishesCandlesOnStairs(GameTestHelper helper) {
		helper.setBlock(SUPPORT, Blocks.OAK_STAIRS);
		SharedSpace space = new SharedSpace(helper);
		space.Hold(Items.CANDLE, 1);
		space.ClickAt(SUPPORT, Direction.UP, new Vec3(0.2, 0.5, 0.8));
		space.Hold(Items.FLINT_AND_STEEL, 1);
		space.ClickItem(SUPPORT, Blocks.CANDLE, Direction.UP);
		helper.assertTrue(space.State(SUPPORT, Blocks.CANDLE).getValue(CandleBlock.LIT), "The candle is not lit");
		helper.setBlock(SUPPORT, helper.getBlockState(SUPPORT).setValue(BlockStateProperties.WATERLOGGED, true));
		helper.assertTrue(!space.State(SUPPORT, Blocks.CANDLE).getValue(CandleBlock.LIT), "The candle burns in water");
		helper.setBlock(SUPPORT, helper.getBlockState(SUPPORT).setValue(BlockStateProperties.WATERLOGGED, false));
		helper.assertTrue(!space.State(SUPPORT, Blocks.CANDLE).getValue(CandleBlock.WATERLOGGED), "The candle is still wet");
		helper.succeed();
	}

	@GameTest
	public void aBucketWashesEverythingAway(GameTestHelper helper) {
		SharedSpace space = Pair(helper, Blocks.STONE, Items.TORCH, Items.CANDLE);
		Pour(helper, Items.WATER_BUCKET);
		helper.assertBlockPresent(Blocks.WATER, TOP);
		helper.assertTrue(space.Cell(TOP).IsEmpty(), "Something is left in the water");
		space.AssertDropped(2);
		helper.succeed();
	}

	@GameTest(maxTicks = 60)
	public void flowingWaterDropsEverything(GameTestHelper helper) {
		SharedSpace space = Pair(helper, Blocks.STONE, Items.TORCH, Items.CANDLE);
		helper.setBlock(TOP.above(), Blocks.WATER);
		// The items soon float out of the test area.
		helper.succeedWhen(() -> {
			helper.assertTrue(space.Cell(TOP).IsEmpty(), "Something is left in the water");
			space.AssertDropped(2);
		});
	}

	@GameTest(padding = 16)
	public void explosionsDropEverything(GameTestHelper helper) {
		SharedSpace space = Pair(helper, Blocks.OBSIDIAN, Items.CANDLE, Items.FLOWER_POT);
		space.MustPut(Items.TORCH, SUPPORT, Direction.UP, 0.9, 0.1);
		Vec3 center = Vec3.atCenterOf(helper.absolutePos(TOP.above()));
		helper.getLevel().explode(null, center.x, center.y, center.z, 2.0F, Level.ExplosionInteraction.TNT);
		space.AssertCount(TOP, 0, "blocks");
		helper.assertTrue(space.Cell(TOP).IsEmpty(), "Data remains after the explosion");
		space.AssertDropped(3);
		helper.succeed();
	}

	@GameTest(maxTicks = 40)
	public void pistonsDropEverything(GameTestHelper helper) {
		SharedSpace space = Pair(helper, Blocks.STONE, Items.TORCH, Items.CANDLE);
		helper.setBlock(TOP.west(), Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
		helper.setBlock(TOP.west(2), Blocks.REDSTONE_BLOCK);
		helper.runAfterDelay(10, () -> {
			helper.assertBlockPresent(Blocks.PISTON_HEAD, TOP);
			helper.assertTrue(space.Cell(TOP).IsEmpty(), "Something is left in the piston");
			space.AssertDropped(2);
			helper.succeed();
		});
	}

	@GameTest
	public void burningArrowsLightTheHitCandle(GameTestHelper helper) {
		SharedSpace space = Pair(helper, Blocks.STONE, Items.CANDLE, RED_CANDLE.asItem());
		Arrow arrow = helper.spawn(EntityTypes.ARROW, new BlockPos(3, 6, 6));
		arrow.igniteForSeconds(100.0F);
		BlockPos pos = helper.absolutePos(TOP);
		Vec3 top = space.Find(TOP, RED_CANDLE).Bounds().getMaxPosition().subtract(0.03, 0.0, 0.03).add(Vec3.atLowerCornerOf(pos));
		helper.getLevel().getBlockState(pos)
			.onProjectileHit(helper.getLevel(), helper.getLevel().getBlockState(pos), new BlockHitResult(top, Direction.UP, pos, false), arrow);
		helper.assertTrue(space.State(TOP, RED_CANDLE).getValue(CandleBlock.LIT), "The hit candle is not lit");
		helper.assertTrue(!space.State(TOP, Blocks.CANDLE).getValue(CandleBlock.LIT), "The other candle is lit");
		helper.succeed();
	}

	@GameTest
	public void middleClickPicksThePart(GameTestHelper helper) {
		SharedSpace space = Pair(helper, Blocks.STONE, Items.CANDLE, Items.FLOWER_POT);
		space.Player().getInventory().clearContent();
		space.Player().getInventory().setItem(0, new ItemStack(Items.CANDLE));
		space.Player().getInventory().setItem(1, new ItemStack(Items.FLOWER_POT));
		BlockPos pos = helper.absolutePos(TOP);
		space.Player().setPos(Vec3.atCenterOf(pos.south()));
		((PartTargetHolder) space.Player().gameMode).wellplaced$setTarget(pos, space.Cell(TOP).Parts().getFirst().Slot());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(space.Player().getGameProfile(), false);
		new ServerGamePacketListenerImpl(helper.getLevel().getServer(), connection, space.Player(), cookie);
		space.Player().connection.handlePickItemFromBlock(new ServerboundPickItemFromBlockPacket(pos, false));
		helper.assertTrue(space.Player().getMainHandItem().is(Items.FLOWER_POT), "Picked " + space.Player().getMainHandItem());
		helper.succeed();
	}

	/** Places the first item, which becomes the main block, and the second one as part. */
	private static SharedSpace Pair(GameTestHelper helper, Block support, Item main, Item part) {
		SharedSpace space = SmallBlockGameTest.On(helper, support);
		space.MustPut(main, SUPPORT, Direction.UP, 0.1, 0.1);
		space.MustPut(part, SUPPORT, Direction.UP, 0.9, 0.9);
		space.AssertCount(TOP, 2, "prepared blocks");
		return space;
	}

	private static void Pour(GameTestHelper helper, Item bucket) {
		((BucketItem) bucket).emptyContents(null, helper.getLevel(), helper.absolutePos(TOP), null);
	}

	private static void AssertLamp(GameTestHelper helper, BlockPos pos, boolean isLit) {
		helper.assertBlockProperty(pos, RedstoneLampBlock.LIT, isLit);
	}
}
