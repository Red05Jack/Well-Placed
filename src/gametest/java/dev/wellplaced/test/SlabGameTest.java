package dev.wellplaced.test;

import dev.wellplaced.part.Seat;
import dev.wellplaced.slab.VerticalMode;
import dev.wellplaced.slab.VerticalSlabBlock;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Tests how blocks sit on, below, and beside slabs and stairs. */
public class SlabGameTest {
	private static final BlockPos SUPPORT = new BlockPos(3, 3, 3);
	private static final BlockPos TOP = SUPPORT.above();
	private static final BlockPos BELOW = SUPPORT.below();
	private static final Vec3i LOWERED = new Vec3i(0, -Seat.HALF, 0);
	private static final Vec3i RAISED = new Vec3i(0, Seat.HALF, 0);

	@GameTest
	public void aFullBlockSitsOnASlab(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper, SlabType.BOTTOM);
		PutOnSlab(space, Items.STONE);
		helper.assertBlockPresent(Blocks.STONE, TOP);
		AssertShift(helper, space, TOP, LOWERED);
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(TOP);
		helper.assertValueEqual(level.getBlockState(pos).getShape(level, pos).bounds(), new AABB(0.0, -0.5, 0.0, 1.0, 0.5, 1.0), "outline");
		Vec3 side = Vec3.atLowerCornerOf(pos).add(0.5, -0.25, 1.5);
		BlockHitResult hit = level.clip(new ClipContext(side, side.add(0.0, 0.0, -1.0), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, space.Player()));
		helper.assertValueEqual(hit.getBlockPos(), pos, "block that is hit at its lower half");
		AABB lowerHalf = new AABB(0.4, -0.4, 0.4, 0.6, -0.2, 0.6).move(pos);
		helper.assertTrue(!level.noCollision(lowerHalf), "The lower half has no collision");
		helper.assertTrue(level.noCollision(lowerHalf.move(0.0, 1.0, 0.0)), "There is an invisible upper half");
		space.Mine(TOP, Blocks.STONE);
		helper.assertBlockPresent(Blocks.AIR, TOP);
		helper.assertTrue(space.Cell(TOP).IsEmpty(), "The height remains without the block");
		helper.succeed();
	}

	@GameTest
	public void heightsNeverChangeLater(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper, SlabType.BOTTOM);
		PutOnSlab(space, Items.STONE);
		helper.setBlock(SUPPORT, Blocks.AIR);
		AssertShift(helper, space, TOP, LOWERED);
		helper.setBlock(SUPPORT, Blocks.OAK_PLANKS);
		AssertShift(helper, space, TOP, LOWERED);
		helper.succeed();
	}

	@GameTest
	public void fourSmallBlocksFitOnASlab(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper, SlabType.BOTTOM);
		for (int count = 0; count < 4; count++) {
			space.Hold(Items.FLOWER_POT, 1);
			Vec3 corner = new Vec3(count % 2 == 0 ? 0.2 : 0.8, 0.5, count < 2 ? 0.2 : 0.8);
			helper.assertTrue(space.ClickAt(SUPPORT, Direction.UP, corner).consumesAction(), "Pot " + count + " was rejected");
		}

		helper.assertValueEqual(space.Cell(SUPPORT).Parts().size(), 4, "pots");
		space.Hold(Items.CANDLE, 1);
		helper.assertTrue(!space.ClickAt(SUPPORT, Direction.UP, new Vec3(0.5, 0.5, 0.5)).consumesAction(), "A fifth block was accepted");
		space.Hold(Items.OAK_SLAB, 1);
		space.ClickAt(SUPPORT, Direction.UP, new Vec3(0.5, 0.5, 0.5));
		helper.assertBlockProperty(SUPPORT, SlabBlock.TYPE, SlabType.BOTTOM);
		helper.setBlock(SUPPORT, Blocks.AIR);
		space.AssertDropped(4);
		helper.succeed();
	}

	@GameTest
	public void aLoweredBlockWorksLikeASlab(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper, SlabType.BOTTOM);
		PutOnSlab(space, Items.GRASS_BLOCK);
		space.Hold(Items.POPPY, 1);
		helper.assertTrue(space.ClickAt(TOP, Direction.UP, new Vec3(0.2, 0.5, 0.2)).consumesAction(), "No flower on lowered grass");
		helper.assertTrue(space.IsPart(TOP, Blocks.POPPY), "The flower is not a part");
		space.Mine(TOP, Blocks.POPPY);
		space.Hold(Items.OAK_PLANKS, 1);
		helper.assertTrue(space.ClickAt(TOP, Direction.UP, new Vec3(0.5, 0.5, 0.5)).consumesAction(), "No second block");
		AssertShift(helper, space, TOP.above(), LOWERED);
		space.Hold(Items.OAK_SLAB, 1);
		helper.assertTrue(space.ClickAt(TOP.above(), Direction.UP, new Vec3(0.5, 0.5, 0.5)).consumesAction(), "No slab on top");
		helper.assertTrue(space.IsPart(TOP.above(), Blocks.OAK_SLAB), "The slab does not close the half block");
		space.MustPut(Items.STONE, TOP.above(), Direction.UP, 0.5, 0.5);
		AssertShift(helper, space, TOP.above(2), Vec3i.ZERO);
		helper.succeed();
	}

	@GameTest
	public void twoSlabsShareABlock(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper, SlabType.BOTTOM);
		PutOnSlab(space, Items.OAK_SLAB);
		helper.assertBlockPresent(Blocks.STONE_SLAB, SUPPORT);
		helper.assertValueEqual(space.State(SUPPORT, Blocks.OAK_SLAB).getValue(SlabBlock.TYPE), SlabType.TOP, "half of the second slab");
		helper.assertBlockPresent(Blocks.AIR, TOP);
		space.MustPut(Items.CANDLE, SUPPORT, Direction.UP, 0.5, 0.5);
		helper.assertBlockPresent(Blocks.CANDLE, TOP);
		space.Mine(SUPPORT, Blocks.STONE_SLAB);
		helper.assertBlockPresent(Blocks.OAK_SLAB, SUPPORT);
		helper.assertBlockProperty(SUPPORT, SlabBlock.TYPE, SlabType.TOP);
		helper.assertBlockPresent(Blocks.CANDLE, TOP);
		space.AssertDropped(1);
		space.Hold(Items.STONE_SLAB, 1);
		helper.assertTrue(space.ClickAt(SUPPORT, Direction.DOWN, new Vec3(0.5, 0.5, 0.5)).consumesAction(), "No slab below");
		helper.assertValueEqual(space.State(SUPPORT, Blocks.STONE_SLAB).getValue(SlabBlock.TYPE), SlabType.BOTTOM, "half of the lower slab");
		space.Mine(SUPPORT, Blocks.STONE_SLAB);
		space.Mine(SUPPORT, Blocks.OAK_SLAB);
		helper.assertBlockPresent(Blocks.AIR, SUPPORT);
		helper.succeed();
	}

	@GameTest
	public void equalSlabsStillMerge(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper, SlabType.BOTTOM);
		PutOnSlab(space, Items.STONE_SLAB);
		helper.assertBlockProperty(SUPPORT, SlabBlock.TYPE, SlabType.DOUBLE);
		helper.assertTrue(space.Cell(SUPPORT).IsEmpty(), "A normal double slab has data");
		helper.succeed();
	}

	@GameTest
	public void blocksHangBelowATopSlab(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper, SlabType.TOP);
		space.Hold(Items.LANTERN, 1);
		helper.assertTrue(space.ClickAt(SUPPORT, Direction.DOWN, new Vec3(0.5, 0.5, 0.5)).consumesAction(), "No lantern below the slab");
		helper.assertTrue(space.State(SUPPORT, Blocks.LANTERN).getValue(LanternBlock.HANGING), "The lantern does not hang");
		space.Mine(SUPPORT, Blocks.LANTERN);
		// The clicked slab is more important than the one on the floor.
		helper.setBlock(BELOW.below(), Blocks.STONE_SLAB);
		space.Hold(Items.STONE, 1);
		helper.assertTrue(space.ClickAt(SUPPORT, Direction.DOWN, new Vec3(0.5, 0.5, 0.5)).consumesAction(), "No block below the slab");
		helper.assertBlockPresent(Blocks.STONE, BELOW);
		AssertShift(helper, space, BELOW, RAISED);
		helper.succeed();
	}

	@GameTest
	public void flatAndTallBlocksSitOnASlab(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper, SlabType.BOTTOM);
		for (Item item : List.of(Items.STONE_PRESSURE_PLATE, Items.RAIL, Items.CHEST, Items.OAK_DOOR, Items.OAK_FENCE, Items.OAK_STAIRS, Items.ANVIL)) {
			PutOnSlab(space, item);
			AssertShift(helper, space, TOP, LOWERED);
			helper.setBlock(TOP.east(), Blocks.STONE);
			helper.setBlock(TOP.east(), Blocks.AIR);
			helper.assertBlockPresent(((BlockItem) item).getBlock(), TOP);
			if (item == Items.OAK_DOOR) {
				AssertShift(helper, space, TOP.above(), LOWERED);
			}

			space.Mine(TOP, ((BlockItem) item).getBlock());
			helper.assertBlockPresent(Blocks.AIR, TOP);
			helper.assertBlockPresent(Blocks.AIR, TOP.above());
		}

		PutOnSlab(space, Items.RAIL);
		int dropped = space.Dropped();
		helper.setBlock(SUPPORT, Blocks.AIR);
		helper.assertBlockPresent(Blocks.AIR, TOP);
		space.AssertDropped(dropped + 1);
		helper.succeed();
	}

	@GameTest
	public void soilStillMatters(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper, SlabType.BOTTOM);
		space.Hold(Items.POPPY, 1);
		helper.assertTrue(!space.ClickAt(SUPPORT, Direction.UP, new Vec3(0.5, 0.5, 0.5)).consumesAction(), "A flower was planted on a slab");
		space.Hold(Items.SUGAR_CANE, 1);
		helper.assertTrue(!space.ClickAt(SUPPORT, Direction.UP, new Vec3(0.5, 0.5, 0.5)).consumesAction(), "Sugar cane was planted on a slab");
		helper.succeed();
	}

	@GameTest
	public void smallBlocksHangOnTheSides(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper, SlabType.BOTTOM);
		space.Hold(Items.STONE_BUTTON, 1);
		helper.assertTrue(space.ClickAt(SUPPORT, Direction.SOUTH, new Vec3(0.5, 0.25, 1.0)).consumesAction(), "No button on the side of the slab");
		AABB button = space.Find(SUPPORT.south(), Blocks.STONE_BUTTON).Bounds();
		helper.assertTrue(button.maxY <= 0.5, "The button is not in front of the slab: " + button);
		PutOnSlab(space, Items.STONE);
		space.Hold(Items.STONE_BUTTON, 1);
		helper.assertTrue(space.ClickAt(TOP, Direction.NORTH, new Vec3(0.5, -0.25, 0.0)).consumesAction(), "No button on the lowered block");
		space.AssertCount(SUPPORT.north(), 1, "buttons");
		helper.setBlock(SUPPORT, Blocks.AIR);
		space.AssertCount(SUPPORT.south(), 0, "buttons without a support");
		space.AssertCount(SUPPORT.north(), 1, "buttons on the remaining block");
		helper.setBlock(TOP, Blocks.AIR);
		space.AssertCount(SUPPORT.north(), 0, "buttons at the end");
		helper.succeed();
	}

	@GameTest
	public void aRowKeepsItsHeight(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper, SlabType.BOTTOM);
		PutOnSlab(space, Items.STONE);
		space.Hold(Items.STONE, 1);
		helper.assertTrue(space.ClickAt(TOP, Direction.EAST, new Vec3(1.0, 0.0, 0.5)).consumesAction(), "No second block");
		AssertShift(helper, space, TOP.east(), LOWERED);
		helper.setBlock(TOP.west().below(), Blocks.STONE);
		space.Hold(Items.STONE, 1);
		helper.assertTrue(space.ClickAt(TOP, Direction.WEST, new Vec3(0.0, 0.0, 0.5)).consumesAction(), "No third block");
		AssertShift(helper, space, TOP.west(), Vec3i.ZERO);
		helper.succeed();
	}

	@GameTest
	public void blocksGoWhereTheWallIsClicked(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper, SlabType.BOTTOM);
		BlockPos wall = TOP.north();
		helper.setBlock(wall, Blocks.DIRT);
		for (Item item : List.of(Items.STONE, Items.OAK_SLAB, Items.OAK_STAIRS, Items.CHEST, Items.OAK_FENCE)) {
			for (double height : new double[] {0.1, 0.4, 0.9}) {
				space.MustPut(item, wall, Direction.SOUTH, 0.5, height);
				helper.assertBlockPresent(((BlockItem) item).getBlock(), TOP);
				AssertShift(helper, space, TOP, Vec3i.ZERO);
				space.Clear(TOP);
			}
		}

		helper.succeed();
	}

	@GameTest
	public void blocksThatNeedAFloorStillSitOnTheSlab(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper, SlabType.BOTTOM);
		BlockPos wall = TOP.north();
		helper.setBlock(wall, Blocks.DIRT);
		for (Item item : List.of(Items.RAIL, Items.STONE_PRESSURE_PLATE, Items.OAK_DOOR, Items.MOSS_CARPET)) {
			space.MustPut(item, wall, Direction.SOUTH, 0.5, 0.4);
			AssertShift(helper, space, TOP, LOWERED);
			space.Mine(TOP, ((BlockItem) item).getBlock());
		}

		helper.succeed();
	}

	@GameTest
	public void blocksGoWhereTheCeilingIsClicked(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper, SlabType.BOTTOM);
		helper.setBlock(TOP.above(), Blocks.DIRT);
		space.MustPut(Items.STONE, TOP.above(), Direction.DOWN, 0.5, 0.5);
		AssertShift(helper, space, TOP, Vec3i.ZERO);
		helper.succeed();
	}

	@GameTest
	public void aBlockBelowALoweredOneTouchesIt(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper, SlabType.BOTTOM);
		PutOnSlab(space, Items.STONE);
		helper.setBlock(SUPPORT, Blocks.AIR);
		helper.setBlock(BELOW, Blocks.STONE_SLAB);
		space.Hold(Items.STONE, 1);
		helper.assertTrue(space.ClickAt(TOP, Direction.DOWN, new Vec3(0.5, -0.5, 0.5)).consumesAction(), "No block below the lowered one");
		AssertShift(helper, space, SUPPORT, LOWERED);
		helper.succeed();
	}

	@GameTest
	public void replacedSnowMakesRoomOnTheSlab(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper, SlabType.BOTTOM);
		PutOnSlab(space, Items.SNOW);
		space.Hold(Items.STONE, 1);
		helper.assertTrue(space.ClickAt(TOP, Direction.SOUTH, new Vec3(0.5, -0.45, 1.0)).consumesAction(), "The snow was not replaced");
		helper.assertBlockPresent(Blocks.STONE, TOP);
		AssertShift(helper, space, TOP, LOWERED);
		helper.succeed();
	}

	@GameTest
	public void uprightSlabsGoWhereTheWallIsClicked(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper, SlabType.BOTTOM);
		helper.setBlock(TOP.north(), Blocks.DIRT);
		VerticalMode.Set(space.Player(), true);
		space.MustPut(Items.OAK_SLAB, TOP.north(), Direction.SOUTH, 0.5, 0.4);
		AssertShift(helper, space, TOP, Vec3i.ZERO);
		helper.assertTrue(helper.getBlockState(TOP).getBlock() instanceof VerticalSlabBlock, "The slab is not upright");
		helper.succeed();
	}

	@GameTest
	public void allStairShapesHoldTheRightNumber(GameTestHelper helper) {
		SharedSpace space = new SharedSpace(helper);
		for (Half half : Half.values()) {
			for (StairsShape shape : StairsShape.values()) {
				helper.setBlock(SUPPORT, Blocks.AIR);
				helper.setBlock(TOP, Blocks.AIR);
				helper.setBlock(BELOW, Blocks.AIR);
				BlockState stair = Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.HALF, half).setValue(StairBlock.SHAPE, shape);
				helper.getLevel().setBlock(helper.absolutePos(SUPPORT), stair, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				int expected = shape == StairsShape.STRAIGHT ? 2 : shape == StairsShape.INNER_LEFT || shape == StairsShape.INNER_RIGHT ? 1 : 3;
				Direction face = half == Half.BOTTOM ? Direction.UP : Direction.DOWN;
				for (int count = 0; count < 16; count++) {
					space.Hold(Items.END_ROD, 1);
					space.ClickAt(SUPPORT, face, new Vec3(count % 4 < 2 ? 0.2 : 0.8, 0.5, count % 2 == 0 ? 0.2 : 0.8));
				}

				helper.assertValueEqual(space.Cell(SUPPORT).Parts().size(), expected, "blocks on the step of " + stair);
			}
		}

		helper.succeed();
	}

	private static SharedSpace OnSlab(GameTestHelper helper, SlabType type) {
		helper.setBlock(SUPPORT, Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, type));
		return new SharedSpace(helper);
	}

	private static void PutOnSlab(SharedSpace space, Item item) {
		space.Hold(item, 1);
		if (!space.ClickAt(SUPPORT, Direction.UP, new Vec3(0.5, 0.5, 0.5)).consumesAction()) {
			throw new IllegalStateException(item + " was not placed on the slab");
		}
	}

	private static void AssertShift(GameTestHelper helper, SharedSpace space, BlockPos pos, Vec3i expected) {
		helper.assertValueEqual(space.Cell(pos).MainShift(), expected, "place of " + space.Main(pos));
	}
}
