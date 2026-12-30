package dev.wellplaced.test;

import dev.wellplaced.part.Part;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Covers how small blocks share a block space on floors, walls, ceilings, stairs, and in stacks. */
public class SmallBlockGameTest {
	private static final BlockPos SUPPORT = new BlockPos(3, 3, 3);
	private static final BlockPos TOP = SUPPORT.above();
	private static final BlockPos BELOW = SUPPORT.below();
	private static final BlockPos SOUTH = SUPPORT.south();
	private static final Block RED_CANDLE = Blocks.DYED_CANDLE.pick(DyeColor.RED);

	@GameTest
	public void aSingleBlockStaysVanilla(GameTestHelper helper) {
		SharedSpace space = On(helper, Blocks.STONE);
		space.MustPut(Items.CANDLE, SUPPORT, Direction.UP, 0.1, 0.1);
		helper.assertBlockPresent(Blocks.CANDLE, TOP);
		helper.assertTrue(space.Cell(TOP).IsEmpty(), "A single candle created additional data");
		helper.succeed();
	}

	@GameTest
	public void fourBlocksShareAFloor(GameTestHelper helper) {
		SharedSpace space = On(helper, Blocks.STONE);
		space.MustPut(Items.CANDLE, SUPPORT, Direction.UP, 0.2, 0.2);
		space.MustPut(Items.FLOWER_POT, SUPPORT, Direction.UP, 0.9, 0.9);
		helper.assertBlockPresent(Blocks.CANDLE, TOP);
		helper.assertTrue(!space.Cell(TOP).MainShift().equals(Vec3i.ZERO), "The first candle did not give way");
		space.MustPut(Items.TORCH, SUPPORT, Direction.UP, 0.9, 0.1);
		space.MustPut(Items.LANTERN, SUPPORT, Direction.UP, 0.1, 0.9);
		space.AssertCount(TOP, 4, "blocks on the floor");
		AssertNoOverlap(helper, space, TOP);
		ItemStack fifth = space.Hold(Items.CANDLE, 1);
		helper.assertTrue(!space.Click(SUPPORT, Direction.UP, 0.5, 0.5).consumesAction(), "A fifth block was accepted");
		helper.assertValueEqual(fifth.getCount(), 1, "items after the rejection");
		space.AssertCount(TOP, 4, "blocks after the rejection");
		helper.succeed();
	}

	@GameTest
	public void fourBlocksShareAWallAndACeiling(GameTestHelper helper) {
		SharedSpace space = On(helper, Blocks.STONE);
		for (int count = 0; count < 4; count++) {
			double u = count % 2 == 0 ? 0.2 : 0.8;
			double v = count < 2 ? 0.2 : 0.8;
			space.MustPut(Items.STONE_BUTTON, SUPPORT, Direction.SOUTH, u, v);
			space.MustPut(Items.LANTERN, SUPPORT, Direction.DOWN, u, v);
		}

		space.AssertCount(SOUTH, 4, "buttons on the wall");
		space.AssertCount(BELOW, 4, "lanterns below the ceiling");
		AssertNoOverlap(helper, space, SOUTH);
		AssertNoOverlap(helper, space, BELOW);
		space.Items(BELOW).forEach(item -> helper.assertTrue(item.state().getValue(LanternBlock.HANGING), "A lantern does not hang"));
		helper.assertTrue(!space.Put(Items.STONE_BUTTON, SUPPORT, Direction.SOUTH, 0.5, 0.5).consumesAction(), "A fifth button was accepted");
		helper.assertTrue(!space.Put(Items.LANTERN, SUPPORT, Direction.DOWN, 0.5, 0.5).consumesAction(), "A fifth lantern was accepted");
		helper.succeed();
	}

	@GameTest
	public void leversAndWallTorchesNeedTwoSlots(GameTestHelper helper) {
		SharedSpace space = On(helper, Blocks.STONE);
		space.MustPut(Items.LEVER, SUPPORT, Direction.UP, 0.2, 0.5);
		space.MustPut(Items.LEVER, SUPPORT, Direction.UP, 0.8, 0.5);
		helper.assertTrue(!space.Put(Items.CANDLE, SUPPORT, Direction.UP, 0.5, 0.5).consumesAction(), "A candle fits next to two levers");
		space.AssertCount(TOP, 2, "levers");
		space.MustPut(Items.TORCH, SUPPORT, Direction.SOUTH, 0.2, 0.5);
		space.MustPut(Items.TORCH, SUPPORT, Direction.SOUTH, 0.8, 0.5);
		helper.assertBlockPresent(Blocks.WALL_TORCH, SOUTH);
		space.AssertCount(SOUTH, 2, "wall torches");
		helper.assertTrue(!space.Put(Items.STONE_BUTTON, SUPPORT, Direction.SOUTH, 0.5, 0.5).consumesAction(), "A button fits next to two torches");
		helper.succeed();
	}

	@GameTest
	public void leversStandSideBySide(GameTestHelper helper) {
		SharedSpace space = On(helper, Blocks.STONE);
		for (float firstTurn : new float[] {0.0F, 90.0F}) {
			for (float secondTurn : new float[] {0.0F, 90.0F, 180.0F}) {
				for (double[] click : new double[][] {{0.5, 0.95}, {0.95, 0.5}, {0.1, 0.1}}) {
					space.Clear(TOP);
					space.Player().setYRot(firstTurn);
					space.MustPut(Items.LEVER, SUPPORT, Direction.UP, 0.5, 0.5);
					space.Player().setYRot(secondTurn);
					boolean isPlaced = space.Put(Items.LEVER, SUPPORT, Direction.UP, click[0], click[1]).consumesAction();
					helper.assertTrue(isPlaced, "No second lever at " + click[0] + ", " + click[1] + " turned " + firstTurn + ", " + secondTurn);
					space.AssertCount(TOP, 2, "levers");
					AABB first = space.Items(TOP).getFirst().Bounds();
					AABB second = space.Items(TOP).getLast().Bounds();
					boolean isLongAlongX = first.getXsize() > first.getZsize();
					helper.assertValueEqual(second.getXsize() > second.getZsize(), isLongAlongX, "direction of the second lever");
					Vec3 distance = second.getCenter().subtract(first.getCenter());
					helper.assertValueEqual(isLongAlongX ? distance.x() : distance.z(), 0.0, "distance along the long side");
					AssertNoOverlap(helper, space, TOP);
				}
			}
		}

		helper.succeed();
	}

	@GameTest
	public void smallBlocksKeepAGap(GameTestHelper helper) {
		SharedSpace space = On(helper, Blocks.STONE);
		Item[] items = {Items.FLOWER_POT, Items.LANTERN, Items.CANDLE, Items.TORCH};
		for (int count = 2; count <= 4; count++) {
			for (Item item : items) {
				for (int x = 1; x <= 5; x++) {
					BlockPos support = new BlockPos(x, SUPPORT.getY(), 1 + count);
					helper.setBlock(support, Blocks.STONE);
					space.Clear(support.above());
					for (int index = 0; index < count; index++) {
						space.MustPut(item, support, Direction.UP, index % 2 == 0 ? 0.2 : 0.8, index == 0 || index == 3 ? 0.2 : 0.8);
					}

					AssertGap(helper, space, support.above());
				}
			}
		}

		helper.succeed();
	}

	/** Checks that at least one sixteenth of a block is between the hitboxes. */
	private static void AssertGap(GameTestHelper helper, SharedSpace space, BlockPos pos) {
		List<Part> items = space.Items(pos);
		for (Part first : items) {
			for (Part second : items) {
				boolean isApart = first == second || !first.Bounds().inflate(0.99 / 16.0).intersects(second.Bounds());
				helper.assertTrue(isApart, "No gap between " + first + " and " + second);
			}
		}
	}

	@GameTest
	public void floorAndWallShareOneSpace(GameTestHelper helper) {
		SharedSpace space = On(helper, Blocks.STONE);
		helper.setBlock(TOP.north(), Blocks.STONE);
		space.MustPut(Items.CANDLE, SUPPORT, Direction.UP, 0.5, 0.5);
		space.MustPut(Items.STONE_BUTTON, TOP.north(), Direction.SOUTH, 0.5, 0.8);
		space.MustPut(Items.TORCH, SUPPORT, Direction.UP, 0.8, 0.9);
		space.AssertCount(TOP, 3, "blocks");
		AssertNoOverlap(helper, space, TOP);
		helper.setBlock(TOP.north(), Blocks.AIR);
		space.AssertCount(TOP, 2, "blocks without the wall");
		space.AssertDropped(1);
		helper.succeed();
	}

	@GameTest
	public void aClickOnASmallBlockPlacesBesideIt(GameTestHelper helper) {
		SharedSpace space = On(helper, Blocks.STONE);
		space.MustPut(Items.LANTERN, SUPPORT, Direction.UP, 0.5, 0.5);
		space.Hold(Items.CANDLE, 1);
		helper.assertTrue(space.ClickItem(TOP, Blocks.LANTERN, Direction.EAST).consumesAction(), "The candle was not placed");
		space.AssertCount(TOP, 2, "blocks");
		double lantern = space.Find(TOP, Blocks.LANTERN).Bounds().getCenter().x;
		helper.assertTrue(space.Find(TOP, Blocks.CANDLE).Bounds().getCenter().x > lantern, "The candle does not stand on the clicked side");
		helper.assertBlockPresent(Blocks.AIR, TOP.east());
		helper.succeed();
	}

	@GameTest
	public void equalCandlesFormAGroupOnlyWhenClicked(GameTestHelper helper) {
		SharedSpace space = On(helper, Blocks.STONE);
		space.MustPut(Items.CANDLE, SUPPORT, Direction.UP, 0.5, 0.5);
		space.Hold(Items.CANDLE, 1);
		helper.assertTrue(space.ClickItem(TOP, Blocks.CANDLE, Direction.UP).consumesAction(), "The candle was not added to the group");
		helper.assertValueEqual(space.Main(TOP).getValue(CandleBlock.CANDLES), 2, "candles in the group");
		space.AssertCount(TOP, 1, "groups");
		space.MustPut(Items.CANDLE, SUPPORT, Direction.UP, 0.9, 0.9);
		space.AssertCount(TOP, 2, "groups after a click on the floor");
		helper.assertValueEqual(space.Main(TOP).getValue(CandleBlock.CANDLES), 2, "candles in the first group");
		helper.succeed();
	}

	@GameTest
	public void flowersNeedSoil(GameTestHelper helper) {
		SharedSpace space = On(helper, Blocks.STONE);
		space.MustPut(Items.CANDLE, SUPPORT, Direction.UP, 0.2, 0.2);
		helper.assertTrue(!space.Put(Items.POPPY, SUPPORT, Direction.UP, 0.8, 0.8).consumesAction(), "A flower was planted on stone");
		helper.setBlock(TOP, Blocks.AIR);
		helper.setBlock(SUPPORT, Blocks.OAK_STAIRS);
		helper.assertTrue(!space.ClickAt(SUPPORT, Direction.UP, new Vec3(0.3, 0.5, 0.8)).consumesAction(), "A flower was planted on a stair");
		helper.setBlock(SUPPORT, Blocks.GRASS_BLOCK);
		space.MustPut(Items.CANDLE, SUPPORT, Direction.UP, 0.2, 0.2);
		space.MustPut(Items.POPPY, SUPPORT, Direction.UP, 0.8, 0.8);
		space.MustPut(Items.SHORT_GRASS, SUPPORT, Direction.UP, 0.2, 0.8);
		space.AssertCount(TOP, 3, "blocks on grass");
		helper.succeed();
	}

	@GameTest
	public void aNormalBlockStillReplacesGrass(GameTestHelper helper) {
		SharedSpace space = On(helper, Blocks.GRASS_BLOCK);
		helper.setBlock(TOP, Blocks.SHORT_GRASS);
		space.MustPut(Items.POPPY, SUPPORT, Direction.UP, 0.8, 0.8);
		helper.assertTrue(space.IsPart(TOP, Blocks.POPPY), "The flower replaced the grass");
		space.MustPut(Items.STONE, SUPPORT, Direction.UP, 0.5, 0.5);
		helper.assertBlockPresent(Blocks.STONE, TOP);
		space.AssertCount(TOP, 0, "small blocks");
		helper.assertItemEntityCountIs(Items.POPPY, TOP, 2.0, 1);
		helper.succeed();
	}

	@GameTest
	public void stairsHoldAllSmallBlocks(GameTestHelper helper) {
		SharedSpace space = On(helper, Blocks.OAK_STAIRS);
		space.Hold(Items.FLOWER_POT, 1);
		helper.assertTrue(space.ClickAt(SUPPORT, Direction.UP, new Vec3(0.2, 0.5, 0.8)).consumesAction(), "No pot on the step");
		space.Hold(Items.STONE_BUTTON, 1);
		helper.assertTrue(space.ClickAt(SUPPORT, Direction.SOUTH, new Vec3(0.8, 0.75, 0.5)).consumesAction(), "No button on the riser");
		helper.assertValueEqual(space.Cell(SUPPORT).Parts().size(), 2, "parts on the stair");
		space.Hold(Items.CANDLE, 1);
		helper.assertTrue(!space.ClickAt(SUPPORT, Direction.UP, new Vec3(0.8, 0.5, 0.9)).consumesAction(), "The step holds a third block");
		helper.succeed();
	}

	@GameTest
	public void aTallBlockOnAStepNeedsFreeSpaceAbove(GameTestHelper helper) {
		SharedSpace space = On(helper, Blocks.OAK_STAIRS);
		helper.setBlock(TOP, Blocks.STONE);
		space.Hold(Items.TORCH, 1);
		helper.assertTrue(!space.ClickAt(SUPPORT, Direction.UP, new Vec3(0.2, 0.5, 0.8)).consumesAction(), "The torch reaches into the block above");
		space.Hold(Items.CANDLE, 1);
		helper.assertTrue(space.ClickAt(SUPPORT, Direction.UP, new Vec3(0.2, 0.5, 0.8)).consumesAction(), "The candle was rejected");
		helper.succeed();
	}

	@GameTest
	public void aStackTakesTheExactPlace(GameTestHelper helper) {
		SharedSpace space = On(helper, Blocks.STONE);
		space.MustPut(Items.IRON_CHAIN, SUPPORT, Direction.DOWN, 0.2, 0.2);
		space.MustPut(Items.END_ROD, SUPPORT, Direction.DOWN, 0.8, 0.8);
		space.Hold(Items.LANTERN, 1);
		helper.assertTrue(space.ClickItem(BELOW, Blocks.IRON_CHAIN, Direction.DOWN).consumesAction(), "The lantern was not placed");
		BlockPos lower = BELOW.below();
		helper.assertBlockPresent(Blocks.LANTERN, lower);
		Vec3i chain = space.Find(BELOW, Blocks.IRON_CHAIN).shift();
		helper.assertTrue(chain.getX() != 0 && chain.getZ() != 0, "The chain is in the middle");
		AssertSamePlace(helper, chain, space.Find(lower, Blocks.LANTERN).shift());

		space.Mine(BELOW, Blocks.IRON_CHAIN);
		helper.assertBlockPresent(Blocks.AIR, lower);
		space.AssertDropped(2);
		helper.succeed();
	}

	@GameTest
	public void theWholeStackMoves(GameTestHelper helper) {
		SharedSpace space = On(helper, Blocks.STONE);
		space.MustPut(Items.IRON_CHAIN, SUPPORT, Direction.DOWN, 0.5, 0.5);
		space.Hold(Items.IRON_CHAIN, 1);
		helper.assertTrue(space.ClickItem(BELOW, Blocks.IRON_CHAIN, Direction.DOWN).consumesAction(), "The second chain was not placed");
		space.Hold(Items.LANTERN, 1);
		helper.assertTrue(space.ClickItem(BELOW.below(), Blocks.IRON_CHAIN, Direction.DOWN).consumesAction(), "The lantern was not placed");
		space.MustPut(Items.LANTERN, SUPPORT, Direction.DOWN, 0.9, 0.9);
		Vec3i top = space.Find(BELOW, Blocks.IRON_CHAIN).shift();
		helper.assertTrue(!top.equals(Vec3i.ZERO), "The upper chain did not move");
		AssertSamePlace(helper, top, space.Find(BELOW.below(), Blocks.IRON_CHAIN).shift());
		AssertSamePlace(helper, top, space.Find(BELOW.below(2), Blocks.LANTERN).shift());
		space.AssertDropped(0);
		helper.succeed();
	}

	@GameTest
	public void theNextBlockBecomesTheMainBlock(GameTestHelper helper) {
		SharedSpace space = On(helper, Blocks.STONE);
		space.MustPut(Items.CANDLE, SUPPORT, Direction.UP, 0.2, 0.2);
		space.MustPut(Items.FLOWER_POT, SUPPORT, Direction.UP, 0.9, 0.9);
		space.MustPut(Items.TORCH, SUPPORT, Direction.UP, 0.9, 0.1);
		AABB pot = space.Find(TOP, Blocks.FLOWER_POT).Bounds();
		AABB torch = space.Find(TOP, Blocks.TORCH).Bounds();
		space.Mine(TOP, Blocks.CANDLE);
		helper.assertBlockPresent(Blocks.FLOWER_POT, TOP);
		space.AssertCount(TOP, 2, "remaining blocks");
		helper.assertValueEqual(space.Find(TOP, Blocks.FLOWER_POT).Bounds(), pot, "place of the pot");
		helper.assertValueEqual(space.Find(TOP, Blocks.TORCH).Bounds(), torch, "place of the torch");
		space.AssertDropped(1);
		space.Mine(TOP, Blocks.FLOWER_POT);
		space.Mine(TOP, Blocks.TORCH);
		helper.assertBlockPresent(Blocks.AIR, TOP);
		helper.assertTrue(space.Cell(TOP).IsEmpty(), "Data remains at an empty position");
		space.AssertDropped(3);
		helper.succeed();
	}

	@GameTest
	public void everythingDropsWithTheSupport(GameTestHelper helper) {
		SharedSpace space = On(helper, Blocks.STONE);
		space.MustPut(Items.TORCH, SUPPORT, Direction.UP, 0.2, 0.2);
		space.MustPut(Items.LANTERN, SUPPORT, Direction.UP, 0.9, 0.9);
		space.MustPut(Items.STONE_BUTTON, SUPPORT, Direction.UP, 0.9, 0.1);
		space.MustPut(Items.REDSTONE_TORCH, SUPPORT, Direction.UP, 0.1, 0.9);
		helper.setBlock(SUPPORT, Blocks.AIR);
		helper.assertBlockPresent(Blocks.AIR, TOP);
		helper.assertTrue(space.Cell(TOP).IsEmpty(), "Something floats: " + space.Items(TOP));
		space.AssertDropped(4);
		helper.succeed();
	}

	@GameTest(padding = 16, maxTicks = 100)
	public void neverLosesOrDuplicatesItems(GameTestHelper helper) {
		SharedSpace space = On(helper, Blocks.STONE);
		helper.setBlock(TOP.north(), Blocks.STONE);
		helper.setBlock(TOP.above(), Blocks.STONE);
		List<Item> kinds = List.of(
			Items.CANDLE, RED_CANDLE.asItem(), Items.TORCH, Items.LEVER, Items.STONE_BUTTON, Items.FLOWER_POT, Items.LANTERN, Items.IRON_CHAIN, Items.REDSTONE_TORCH
		);
		RandomSource random = RandomSource.create(11L);
		int placed = 0;
		for (int step = 0; step < 400; step++) {
			List<Part> items = space.Items(TOP);
			String action;
			if (items.isEmpty() || random.nextInt(3) > 0) {
				Item kind = kinds.get(random.nextInt(kinds.size()));
				ItemStack stack = space.Hold(kind, 1);
				int surface = random.nextInt(4);
				double u = random.nextDouble();
				double v = random.nextDouble();
				if (surface == 3 && !items.isEmpty()) {
					space.ClickItem(TOP, items.get(random.nextInt(items.size())).state().getBlock(), Direction.getRandom(random));
				} else if (surface == 2) {
					space.Click(TOP.north(), Direction.SOUTH, u, v);
				} else if (surface == 1) {
					space.Click(TOP.above(), Direction.DOWN, u, v);
				} else {
					space.Click(SUPPORT, Direction.UP, u, v);
				}

				placed += 1 - stack.getCount();
				action = "placing " + kind;
			} else if (random.nextInt(12) == 0) {
				helper.setBlock(SUPPORT, Blocks.AIR);
				helper.setBlock(SUPPORT, Blocks.STONE);
				action = "breaking the floor";
			} else {
				Block block = items.get(random.nextInt(items.size())).state().getBlock();
				space.Mine(TOP, block);
				action = "mining " + block;
			}

			int standing = 0;
			for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(7, 7, 7))) {
				standing += space.Items(pos).stream().mapToInt(SmallBlockGameTest::ItemCount).sum();
			}

			helper.assertValueEqual(standing + space.Dropped(), placed, "items after step " + step + ", " + action + ", " + space.Items(TOP));
		}

		helper.assertTrue(placed > 60, "Too few blocks were placed for a useful test: " + placed);
		helper.succeed();
	}

	private static int ItemCount(Part part) {
		return part.state().hasProperty(CandleBlock.CANDLES) ? part.state().getValue(CandleBlock.CANDLES) : 1;
	}

	static SharedSpace On(GameTestHelper helper, Block support) {
		helper.setBlock(SUPPORT, support);
		return new SharedSpace(helper);
	}

	private static void FillFloor(SharedSpace space) {
		space.MustPut(Items.CANDLE, SUPPORT, Direction.UP, 0.2, 0.2);
		space.MustPut(Items.FLOWER_POT, SUPPORT, Direction.UP, 0.9, 0.9);
		space.MustPut(Items.TORCH, SUPPORT, Direction.UP, 0.9, 0.1);
		space.MustPut(Items.LANTERN, SUPPORT, Direction.UP, 0.1, 0.9);
	}

	private static void AssertSamePlace(GameTestHelper helper, Vec3i expected, Vec3i actual) {
		helper.assertTrue(expected.getX() == actual.getX() && expected.getZ() == actual.getZ(), "Different places: " + expected + " and " + actual);
	}

	private static void AssertNoOverlap(GameTestHelper helper, SharedSpace space, BlockPos pos) {
		List<Part> items = space.Items(pos);
		for (Part first : items) {
			for (Part second : items) {
				boolean isApart = first == second || !first.Bounds().deflate(1.0E-6).intersects(second.Bounds());
				helper.assertTrue(isApart, "Two hitboxes overlap: " + first + " and " + second);
			}
		}
	}
}
