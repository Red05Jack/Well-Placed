package dev.wellplaced.test;

import dev.wellplaced.part.Part;
import dev.wellplaced.part.PartCell;
import dev.wellplaced.part.PartStorage;
import dev.wellplaced.part.Rows;
import dev.wellplaced.part.RowShape;
import dev.wellplaced.slab.VerticalSlabs;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.Vec3;

/** Tests two rows of fences, walls, panes, and gates in one block space. */
public class FenceGameTest {
	private static final BlockPos POS = new BlockPos(3, 2, 3);
	private static final int SHIFT = RowShape.SHIFT;

	@GameTest
	public void smallBlocksPushTheFenceAside(GameTestHelper helper) {
		SharedSpace space = Row(helper, Blocks.OAK_FENCE);
		helper.assertTrue(space.Cell(POS).IsEmpty(), "A single row must stay normal");
		ClickSide(space, Items.CANDLE, Direction.SOUTH, 0.2);
		AssertShift(helper, space.Main(POS), space.Cell(POS).MainShift(), 0, -SHIFT);
		space.Hold(Items.FLOWER_POT, 1);
		space.ClickAt(POS.below(), Direction.UP, new Vec3(0.8, 1.0, 0.1));
		AssertShift(helper, space.Main(POS), space.Cell(POS).MainShift(), 0, -SHIFT);
		space.AssertCount(POS, 3, "blocks next to each other");
		space.Hold(Items.CANDLE, 1);
		helper.assertFalse(space.ClickAt(POS.below(), Direction.UP, new Vec3(0.5, 1.0, 0.9)).consumesAction(), "A third block was placed");
		helper.assertFalse(space.ClickAt(POS, Direction.NORTH, new Vec3(0.1, 0.5, 0.0625)).consumesAction(), "A block was placed inside the fence");
		AssertLinked(helper, space.Main(POS), Direction.EAST, Direction.WEST);
		helper.succeed();
	}

	@GameTest
	public void theFenceMovesAwayFromTheClickedSide(GameTestHelper helper) {
		for (Direction side : Direction.Plane.HORIZONTAL) {
			helper.setBlock(POS, Blocks.AIR);
			helper.setBlock(POS.below(), Blocks.STONE);
			helper.setBlock(POS, Blocks.OAK_FENCE);
			SharedSpace space = new SharedSpace(helper);
			ClickSide(space, Items.CANDLE, side, 0.5);
			AssertShift(helper, space.Main(POS), space.Cell(POS).MainShift(), -side.getStepX() * SHIFT, -side.getStepZ() * SHIFT);
			space.Mine(POS, Blocks.CANDLE);
			AssertShift(helper, space.Main(POS), space.Cell(POS).MainShift(), -side.getStepX() * SHIFT, -side.getStepZ() * SHIFT);
		}

		helper.succeed();
	}

	@GameTest
	public void twoRowsRunSideBySide(GameTestHelper helper) {
		for (Block block : List.of(Blocks.OAK_FENCE, Blocks.COBBLESTONE_WALL, Blocks.GLASS_PANE, Blocks.IRON_BARS)) {
			SharedSpace space = Row(helper, block);
			ClickSide(space, block.asItem(), Direction.SOUTH, 0.3);
			helper.assertValueEqual(RowsAt(helper, POS).size(), 2, "rows of " + block);
			for (Part row : RowsAt(helper, POS)) {
				helper.assertValueEqual(row.bends(), RowShape.Bit(Direction.EAST) | RowShape.Bit(Direction.WEST), "bends of " + row);
			}

			AssertLinked(helper, space.Main(POS.east()), Direction.WEST);
			ClickSide(space, POS.east(), block.asItem(), Direction.SOUTH, 0.3);
			ClickSide(space, POS.west(), block.asItem(), Direction.SOUTH, 0.5);
			for (BlockPos pos : List.of(POS.west(), POS, POS.east())) {
				List<Part> rows = RowsAt(helper, pos);
				helper.assertValueEqual(rows.stream().map(row -> row.shift().getZ()).toList(), List.of(-SHIFT, SHIFT), "places of the rows");
				helper.assertTrue(rows.stream().allMatch(row -> row.bends() == 0), "Straight rows are bent: " + rows);
			}

			for (Part row : RowsAt(helper, POS)) {
				AssertLinked(helper, row.state(), Direction.EAST, Direction.WEST);
			}
		}

		helper.succeed();
	}

	@GameTest
	public void rowsRunAroundCorners(GameTestHelper helper) {
		SharedSpace space = Corner(helper);
		ClickSide(space, POS.east(), Items.OAK_FENCE, Direction.NORTH, 0.6);
		ClickSide(space, POS, Items.OAK_FENCE, Direction.NORTH, 0.8);
		ClickSide(space, POS.south(), Items.OAK_FENCE, Direction.WEST, 0.6);
		List<Part> corner = RowsAt(helper, POS);
		helper.assertValueEqual(corner.size(), 2, "rows in the corner");
		for (Part row : corner) {
			AssertLinked(helper, row.state(), Direction.EAST, Direction.SOUTH);
			helper.assertValueEqual(row.bends(), 0, "bends of " + row);
			helper.assertValueEqual(row.shift().getX(), row.shift().getZ(), "place in the corner");
		}

		AssertShift(helper, corner.get(1).state(), corner.get(1).shift(), -SHIFT, -SHIFT);
		for (BlockPos pos : List.of(POS.east(), POS.south())) {
			Direction back = pos.equals(POS.east()) ? Direction.WEST : Direction.NORTH;
			helper.assertValueEqual(RowsAt(helper, pos).size(), 2, "rows at " + pos);
			RowsAt(helper, pos).forEach(row -> AssertLinked(helper, row.state(), back));
		}

		helper.succeed();
	}

	@GameTest
	public void innerRowsRunAroundCornersToo(GameTestHelper helper) {
		SharedSpace space = Corner(helper);
		ClickSide(space, POS, Items.OAK_FENCE, Direction.SOUTH, 0.9);
		ClickSide(space, POS.east(), Items.OAK_FENCE, Direction.SOUTH, 0.6);
		ClickSide(space, POS.south(), Items.OAK_FENCE, Direction.EAST, 0.6);
		for (Part row : RowsAt(helper, POS)) {
			AssertLinked(helper, row.state(), Direction.EAST, Direction.SOUTH);
			helper.assertValueEqual(row.bends(), 0, "bends of " + row);
		}

		AssertShift(helper, RowsAt(helper, POS).get(1).state(), RowsAt(helper, POS).get(1).shift(), SHIFT, SHIFT);
		helper.succeed();
	}

	@GameTest(maxTicks = 100)
	public void cornersOfPanesStayClean(GameTestHelper helper) {
		List<BlockPos> front = List.of(POS.west(), POS, POS.east());
		for (List<Integer> order : List.of(List.of(0, 1, 2), List.of(1, 0, 2), List.of(2, 0, 1), List.of(0, 2, 1))) {
			for (double along : new double[] {0.2, 0.5, 0.8}) {
				SharedSpace space = PaneBox(helper);
				// The pane in the corner only has an arm to the inside.
				double[] clicks = {Math.max(along, 0.5), along, Math.min(along, 0.5)};
				order.forEach(index -> ClickSide(space, front.get(index), Items.OAK_FENCE, Direction.SOUTH, clicks[index]));
				AssertClean(helper, front, "fences in order " + order + " at " + along);
			}
		}

		helper.succeed();
	}

	@GameTest
	public void cornersClickedFromTheOtherSideStayClean(GameTestHelper helper) {
		for (double along : new double[] {0.2, 0.5}) {
			SharedSpace space = PaneBox(helper);
			ClickSide(space, POS.west(), Items.OAK_FENCE, Direction.WEST, along);
			ClickSide(space, POS, Items.OAK_FENCE, Direction.SOUTH, 0.5);
			ClickSide(space, POS.east(), Items.OAK_FENCE, Direction.EAST, along);
			AssertClean(helper, List.of(POS.west(), POS, POS.east()), "corners clicked at " + along);
		}

		helper.succeed();
	}

	@GameTest
	public void singleCornersFollowTheClickedSide(GameTestHelper helper) {
		for (double along : new double[] {0.1, 0.3, 0.5}) {
			for (Direction side : List.of(Direction.SOUTH, Direction.EAST)) {
				SharedSpace space = PaneBox(helper);
				ClickSide(space, POS.east(), Items.OAK_FENCE, side, along);
				for (Part row : RowsAt(helper, POS.east())) {
					int distance = row.state().is(Blocks.GLASS_PANE) ? -SHIFT : SHIFT;
					AssertShift(helper, row.state(), row.shift(), side.getStepX() * distance, side.getStepZ() * distance);
				}
			}
		}

		helper.succeed();
	}

	@GameTest
	public void panesNextToFencesStayClean(GameTestHelper helper) {
		SharedSpace space = PaneBox(helper);
		List<BlockPos> front = List.of(POS.west(), POS, POS.east());
		front.forEach(space::Clear);
		front.forEach(pos -> helper.setBlock(pos, Blocks.OAK_FENCE));
		front.forEach(pos -> ClickSide(space, pos, Items.GLASS_PANE, Direction.NORTH, 0.5));
		AssertClean(helper, front, "panes behind fences");
		helper.succeed();
	}

	@GameTest(maxTicks = 100)
	public void fencesRunAroundAWholeBoxOfPanes(GameTestHelper helper) {
		SharedSpace space = PaneBox(helper);
		BlockPos middle = POS.north();
		ClickSide(space, POS, Items.OAK_FENCE, Direction.SOUTH, 0.5);
		ClickSide(space, POS.west(), Items.OAK_FENCE, Direction.SOUTH, 0.5);
		ClickSide(space, middle.west(), Items.OAK_FENCE, Direction.WEST, 0.5);
		ClickSide(space, middle.west().north(), Items.OAK_FENCE, Direction.WEST, 0.5);
		ClickSide(space, middle.north(), Items.OAK_FENCE, Direction.NORTH, 0.5);
		ClickSide(space, middle.east().north(), Items.OAK_FENCE, Direction.NORTH, 0.5);
		ClickSide(space, middle.east(), Items.OAK_FENCE, Direction.EAST, 0.5);
		ClickSide(space, POS.east(), Items.OAK_FENCE, Direction.EAST, 0.5);
		for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockPos corner = middle.relative(side).relative(side.getClockWise());
			for (BlockPos pos : List.of(middle.relative(side), corner)) {
				List<Part> rows = RowsAt(helper, pos);
				helper.assertValueEqual(rows.size(), 2, "rows at " + pos);
				rows.forEach(row -> helper.assertValueEqual(row.bends(), 0, "bends of " + row));
			}

			RowsAt(helper, corner).forEach(row -> AssertLinked(helper, row.state(), side.getOpposite(), side.getCounterClockWise()));
		}

		helper.succeed();
	}

	/** Checks that the panes and the fences at the front run straight, and that the panes still lead to the sides. */
	private static void AssertClean(GameTestHelper helper, List<BlockPos> front, String description) {
		for (BlockPos pos : front) {
			List<Part> rows = RowsAt(helper, pos);
			helper.assertValueEqual(rows.size(), 2, "rows, " + description);
			for (Part row : rows) {
				boolean isPane = row.state().is(Blocks.GLASS_PANE);
				helper.assertValueEqual(row.shift(), new Vec3i(0, 0, isPane ? -SHIFT : SHIFT), "place of " + row + ", " + description);
				helper.assertValueEqual(row.bends(), 0, "bends of " + row + ", " + description);
				if (pos.getX() != front.getFirst().getX()) {
					AssertLinked(helper, row.state(), Direction.WEST);
				}

				if (isPane && pos.getX() != POS.getX()) {
					AssertLinked(helper, row.state(), Direction.NORTH);
				}
			}
		}

		for (BlockPos pos : List.of(POS.west().north(), POS.east().north())) {
			helper.assertValueEqual(RowsAt(helper, pos).getFirst().bends(), 0, "bends at the sides, " + description);
			AssertLinked(helper, RowsAt(helper, pos).getFirst().state(), Direction.SOUTH, Direction.NORTH);
		}
	}

	/** Builds a square of panes around an empty block space. */
	private static SharedSpace PaneBox(GameTestHelper helper) {
		SharedSpace space = new SharedSpace(helper);
		List<BlockPos> box = BlockPos.betweenClosedStream(POS.west().north(2), POS.east()).map(BlockPos::immutable)
			.filter(pos -> !pos.equals(POS.north())).toList();
		box.forEach(space::Clear);
		box.forEach(pos -> helper.setBlock(pos.below(), Blocks.STONE));
		box.forEach(pos -> helper.setBlock(pos, Blocks.GLASS_PANE));
		return space;
	}

	@GameTest
	public void movedRowsContinueStraight(GameTestHelper helper) {
		SharedSpace space = Row(helper, Blocks.OAK_FENCE);
		for (BlockPos pos : List.of(POS.west(), POS, POS.east())) {
			ClickSide(space, pos, Items.OAK_FENCE, Direction.SOUTH, 0.5);
		}

		BlockPos next = POS.east(2);
		for (int shift : new int[] {SHIFT, -SHIFT}) {
			space.Hold(Items.OAK_FENCE, 1);
			space.ClickAt(POS.east(), Direction.EAST, new Vec3(0.625, 0.5, 0.5 + shift / 16.0));
		}

		helper.assertValueEqual(RowsAt(helper, next).stream().map(row -> row.shift().getZ()).toList(), List.of(SHIFT, -SHIFT), "places of the new posts");
		for (Part row : RowsAt(helper, next)) {
			AssertLinked(helper, row.state(), Direction.WEST);
			helper.assertValueEqual(row.bends(), 0, "bends of " + row);
		}

		helper.succeed();
	}

	@GameTest
	public void postsAndSneakingWorkAsUsual(GameTestHelper helper) {
		helper.setBlock(POS, Blocks.OAK_FENCE);
		SharedSpace space = new SharedSpace(helper);
		ClickSide(space, Items.OAK_FENCE, Direction.EAST, 0.5);
		helper.assertBlockPresent(Blocks.OAK_FENCE, POS.east());
		space.Player().setShiftKeyDown(true);
		ClickSide(space, Items.OAK_FENCE, Direction.SOUTH, 0.5);
		helper.assertBlockPresent(Blocks.OAK_FENCE, POS.south());
		helper.assertTrue(space.Cell(POS).IsEmpty(), "The fence was moved");
		helper.succeed();
	}

	@GameTest
	public void nothingIsLost(GameTestHelper helper) {
		SharedSpace space = Row(helper, Blocks.OAK_FENCE);
		ClickSide(space, Items.SPRUCE_FENCE, Direction.SOUTH, 0.3);
		space.Mine(POS, Blocks.OAK_FENCE);
		space.AssertDropped(1);
		helper.assertBlockPresent(Blocks.SPRUCE_FENCE, POS);
		AssertShift(helper, space.Main(POS), space.Cell(POS).MainShift(), 0, SHIFT);
		AssertLinked(helper, space.Main(POS), Direction.EAST, Direction.WEST);
		ClickSide(space, Items.OAK_FENCE, Direction.NORTH, 0.3);
		space.Mine(POS, Blocks.OAK_FENCE);
		space.AssertDropped(2);
		space.Mine(POS, Blocks.SPRUCE_FENCE);
		space.AssertDropped(3);
		helper.assertTrue(space.Cell(POS).IsEmpty(), "Data remains");
		helper.assertFalse(RowShape.IsConnected(space.Main(POS.east()), Direction.WEST), "The neighbor is still connected");
		helper.succeed();
	}

	@GameTest
	public void gatesOpenOneByOne(GameTestHelper helper) {
		SharedSpace space = Row(helper, Blocks.OAK_FENCE);
		helper.setBlock(POS, Blocks.OAK_FENCE_GATE);
		space.Player().setYRot(180.0F);
		space.Player().setShiftKeyDown(true);
		ClickSide(space, Items.SPRUCE_FENCE_GATE, Direction.SOUTH, 0.3);
		space.Player().setShiftKeyDown(false);
		helper.assertValueEqual(RowsAt(helper, POS).size(), 2, "gates");
		space.Use(POS, Blocks.SPRUCE_FENCE_GATE);
		helper.assertTrue(space.State(POS, Blocks.SPRUCE_FENCE_GATE).getValue(FenceGateBlock.OPEN), "The gate did not open");
		helper.assertFalse(space.State(POS, Blocks.OAK_FENCE_GATE).getValue(FenceGateBlock.OPEN), "The other gate opened too");
		AssertLinked(helper, space.Main(POS.east()), Direction.WEST);
		helper.succeed();
	}

	@GameTest
	public void blocksOnPostsStayInLine(GameTestHelper helper) {
		SharedSpace space = Row(helper, Blocks.OAK_FENCE);
		space.PutOn(Items.TORCH, POS, Direction.UP);
		ClickSide(space, Items.CANDLE, Direction.SOUTH, 0.3);
		AssertShift(helper, space.Main(POS.above()), space.Cell(POS.above()).MainShift(), 0, -SHIFT);
		space.Mine(POS.above(), Blocks.TORCH);
		space.PutOn(Items.LANTERN, POS, Direction.UP);
		AssertShift(helper, space.Main(POS.above()), space.Cell(POS.above()).MainShift(), 0, -SHIFT);
		space.Mine(POS, Blocks.OAK_FENCE);
		helper.assertBlockPresent(Blocks.AIR, POS.above());
		helper.succeed();
	}

	@GameTest
	public void smallBlocksKeepFencesApart(GameTestHelper helper) {
		SharedSpace space = Row(helper, Blocks.OAK_FENCE);
		ClickSide(space, Items.CANDLE, Direction.SOUTH, 0.3);
		helper.setBlock(POS.south(), Blocks.OAK_FENCE);
		helper.assertFalse(RowShape.IsConnected(space.Main(POS), Direction.SOUTH), "The fence goes through the candle");
		helper.assertFalse(RowShape.IsConnected(space.Main(POS.south()), Direction.NORTH), "The connection is one-sided");
		space.Mine(POS, Blocks.CANDLE);
		AssertLinked(helper, space.Main(POS), Direction.SOUTH);
		AssertLinked(helper, space.Main(POS.south()), Direction.NORTH);
		helper.succeed();
	}

	@GameTest
	public void fencesFitNextToOtherBlocks(GameTestHelper helper) {
		helper.setBlock(POS.below(), Blocks.STONE);
		SharedSpace space = new SharedSpace(helper);
		space.MustPut(Items.CANDLE, POS.below(), Direction.UP, 0.2, 0.2);
		space.MustPut(Items.FLOWER_POT, POS.below(), Direction.UP, 0.8, 0.8);
		space.Hold(Items.OAK_FENCE, 1);
		space.ClickItem(POS, Blocks.CANDLE, Direction.SOUTH);
		space.AssertCount(POS, 3, "candle, pot, and fence");
		space.Clear(POS);
		helper.setBlock(POS, VerticalSlabs.FormOf(Blocks.OAK_SLAB).StateOf(Blocks.OAK_SLAB.defaultBlockState(), Direction.NORTH));
		space.Hold(Items.OAK_FENCE, 1);
		space.ClickAt(POS, Direction.SOUTH, new Vec3(0.5, 0.5, 0.5));
		helper.assertValueEqual(RowsAt(helper, POS).size(), 1, "fences next to the slab");
		AssertShift(helper, Blocks.OAK_FENCE.defaultBlockState(), RowsAt(helper, POS).getFirst().shift(), 0, SHIFT);
		helper.succeed();
	}

	@GameTest
	public void onlyTwoRowsFitInTheMiddleOfTheHalves(GameTestHelper helper) {
		for (Block block : List.of(Blocks.OAK_FENCE, Blocks.COBBLESTONE_WALL, Blocks.GLASS_PANE)) {
			for (double[] click : new double[][] {{0.05, 0.1}, {0.3, 0.9}, {0.6, 0.55}, {0.95, 0.95}}) {
				helper.setBlock(POS.below(), Blocks.STONE);
				SharedSpace space = new SharedSpace(helper);
				space.Clear(POS);
				helper.setBlock(POS, block);
				for (int attempt = 0; attempt < 4; attempt++) {
					space.Put(block.asItem(), POS.below(), Direction.UP, click[0], click[1]);
				}

				List<Part> rows = RowsAt(helper, POS);
				helper.assertTrue(rows.size() <= 2, "Too many rows: " + rows);
				rows.forEach(row -> helper.assertTrue(row.shift().getX() == 0 || row.shift().getZ() == 0, "Not in the middle of a half: " + row));
			}

			SharedSpace space = Row(helper, block);
			ClickSide(space, block.asItem(), Direction.SOUTH, 0.5);
			for (Direction side : List.of(Direction.NORTH, Direction.SOUTH)) {
				space.Hold(block.asItem(), 1);
				double edge = side == Direction.NORTH ? 0.0 : 1.0;
				space.ClickAt(POS.below(), Direction.UP, new Vec3(0.5, 1.0, edge));
				helper.assertValueEqual(RowsAt(helper, POS).size(), 2, "rows after a third " + block);
			}
		}

		helper.succeed();
	}

	/** Shaders only know the main block, so a fence must not be hidden behind a plant. */
	@GameTest
	public void fencesComeBeforePlants(GameTestHelper helper) {
		for (Item plant : List.of(Items.POPPY, Items.SHORT_GRASS, Items.OAK_SAPLING)) {
			SharedSpace space = new SharedSpace(helper);
			space.Clear(POS);
			helper.setBlock(POS.below(), Blocks.GRASS_BLOCK);
			int dropped = space.Dropped();
			space.MustPut(plant, POS.below(), Direction.UP, 0.2, 0.2);
			Block flower = Block.byItem(plant);
			helper.assertBlockPresent(flower, POS);
			space.MustPut(Items.OAK_FENCE, POS.below(), Direction.UP, 0.8, 0.8);
			helper.assertBlockPresent(Blocks.OAK_FENCE, POS);
			helper.assertTrue(space.IsPart(POS, flower), "The plant is gone");
			helper.setBlock(POS.east(), Blocks.OAK_FENCE);
			AssertLinked(helper, space.Main(POS), Direction.EAST);
			helper.setBlock(POS.east(), Blocks.AIR);

			space.Mine(POS, Blocks.OAK_FENCE);
			helper.assertBlockPresent(flower, POS);
			helper.assertValueEqual(space.Dropped() - dropped, 1, "items of the fence");
			space.MustPut(Items.OAK_FENCE, POS.below(), Direction.UP, 0.8, 0.8);
			space.Mine(POS, flower);
			helper.assertBlockPresent(Blocks.OAK_FENCE, POS);
			space.Mine(POS, Blocks.OAK_FENCE);
			helper.assertBlockPresent(Blocks.AIR, POS);
			helper.assertTrue(space.Cell(POS).IsEmpty(), "Data remains");
		}

		helper.succeed();
	}

	/** The tree needs the whole block space, so the fence drops instead of vanishing. */
	@GameTest(maxTicks = 100)
	public void treesNextToFencesLoseNothing(GameTestHelper helper) {
		SharedSpace space = new SharedSpace(helper);
		helper.setBlock(POS.below(), Blocks.GRASS_BLOCK);
		space.MustPut(Items.OAK_SAPLING, POS.below(), Direction.UP, 0.2, 0.2);
		space.MustPut(Items.OAK_FENCE, POS.below(), Direction.UP, 0.8, 0.8);
		for (int attempt = 0; attempt < 200 && space.Items(POS).size() > 1; attempt++) {
			space.Hold(Items.BONE_MEAL, 1);
			space.ClickItem(POS, Blocks.OAK_SAPLING, Direction.UP);
		}

		helper.assertBlockPresent(Blocks.OAK_LOG, POS);
		helper.assertTrue(space.Cell(POS).IsEmpty(), "Something is left in the trunk: " + space.Cell(POS).Main());
		helper.assertItemEntityPresent(Items.OAK_FENCE, POS, 3.0);
		helper.succeed();
	}

	@GameTest
	public void hitboxesFollowTheFence(GameTestHelper helper) {
		SharedSpace space = Row(helper, Blocks.OAK_FENCE);
		ClickSide(space, Items.CANDLE, Direction.SOUTH, 0.3);
		VoxelShape shape = space.Main(POS).getShape(helper.getLevel(), helper.absolutePos(POS));
		helper.assertValueEqual(shape.min(Direction.Axis.Z), 2.0 / 16.0, "front of the post");
		helper.assertValueEqual(shape.max(Direction.Axis.Z), 9.0 / 16.0, "end of the pieces that lead to the neighbors");
		helper.assertValueEqual(shape.min(Direction.Axis.X), 0.0, "start of the arm");
		helper.assertValueEqual(shape.max(Direction.Axis.X), 1.0, "end of the arm");
		double height = space.Main(POS).getCollisionShape(helper.getLevel(), helper.absolutePos(POS)).max(Direction.Axis.Y);
		helper.assertValueEqual(height, 1.5, "height of the collision");
		helper.succeed();
	}

	@GameTest
	public void commandsReplaceEverything(GameTestHelper helper) {
		SharedSpace space = Row(helper, Blocks.OAK_FENCE);
		ClickSide(space, Items.SPRUCE_FENCE, Direction.SOUTH, 0.3);
		BlockPos pos = helper.absolutePos(POS);
		CommandSourceStack source = helper.getLevel().getServer().createCommandSourceStack().withLevel(helper.getLevel()).withSuppressedOutput();
		helper.getLevel().getServer().getCommands().performPrefixedCommand(source, "setblock %d %d %d air".formatted(pos.getX(), pos.getY(), pos.getZ()));
		helper.assertBlockPresent(Blocks.AIR, POS);
		helper.assertTrue(space.Cell(POS).IsEmpty(), "Data remains");
		helper.assertFalse(RowShape.IsConnected(space.Main(POS.east()), Direction.WEST), "The neighbor is still connected");
		helper.succeed();
	}

	private static List<Part> RowsAt(GameTestHelper helper, BlockPos pos) {
		return Rows.At(helper.getLevel(), helper.absolutePos(pos));
	}

	private static void AssertShift(GameTestHelper helper, BlockState state, Vec3i shift, int x, int z) {
		helper.assertValueEqual(shift, new Vec3i(x, 0, z), "place of " + state);
	}

	private static void AssertLinked(GameTestHelper helper, BlockState state, Direction... directions) {
		for (Direction direction : directions) {
			helper.assertTrue(RowShape.IsConnected(state, direction), state + " is not connected to " + direction);
		}
	}

	private static void ClickSide(SharedSpace space, Item item, Direction side, double along) {
		ClickSide(space, POS, item, side, along);
	}

	/** Clicks the side of the fence that is the main block. */
	private static void ClickSide(SharedSpace space, BlockPos pos, Item item, Direction side, double along) {
		space.ClickRow(item, pos, side, along);
	}

	/** Builds a floor and a row of three fences from west to east. */
	private static SharedSpace Row(GameTestHelper helper, Block block) {
		for (BlockPos pos : List.of(POS.west(), POS, POS.east())) {
			PartStorage.SetCell(helper.getLevel(), helper.absolutePos(pos), PartCell.EMPTY);
			helper.setBlock(pos, Blocks.AIR);
			helper.setBlock(pos.below(), Blocks.STONE);
		}

		for (BlockPos pos : List.of(POS.west(), POS, POS.east())) {
			helper.setBlock(pos, block);
		}

		return new SharedSpace(helper);
	}

	/** Builds a corner with arms to the east and to the south. */
	private static SharedSpace Corner(GameTestHelper helper) {
		for (BlockPos pos : List.of(POS, POS.east(), POS.south())) {
			helper.setBlock(pos.below(), Blocks.STONE);
			helper.setBlock(pos, Blocks.OAK_FENCE);
		}

		return new SharedSpace(helper);
	}
}
