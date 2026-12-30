package dev.wellplaced.test;

import dev.wellplaced.slab.VerticalSlabs;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.redstone.ExperimentalRedstoneWireEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Tests redstone dust on slabs and stairs. */
public class RedstoneGameTest {
	private static final int LEVEL = 3;
	private static final int ROW = 3;
	private static final BlockPos STEP = new BlockPos(3, LEVEL, ROW);
	private static final BlockPos WEST_SOURCE = new BlockPos(0, LEVEL, ROW);
	private static final BlockPos EAST_SOURCE = new BlockPos(6, LEVEL, ROW);

	@GameTest
	public void lowerSlabsLeadBothWays(GameTestHelper helper) {
		SharedSpace space = Row(helper, Blocks.STONE_SLAB.defaultBlockState());
		space.AssertHeight(STEP.above(), -8);
		AssertBothWays(helper);
		helper.assertBlockProperty(STEP.west(), RedstoneWireBlock.EAST, RedstoneSide.UP);
		helper.assertBlockProperty(STEP.east(), RedstoneWireBlock.WEST, RedstoneSide.UP);
		helper.succeed();
	}

	@GameTest
	public void uprightSlabsLeadBothWaysWhereTheyTouch(GameTestHelper helper) {
		for (Direction facing : List.of(Direction.NORTH, Direction.SOUTH)) {
			Row(helper, Upright(facing));
			AssertBothWays(helper);
			AABB dust = Outline(helper, STEP.above());
			boolean isNorth = facing == Direction.NORTH;
			helper.assertTrue(isNorth ? dust.maxZ <= 0.5 : dust.minZ >= 0.5, "The dust lies next to the slab: " + dust);
			helper.setBlock(STEP, Blocks.AIR);
			helper.assertBlockPresent(Blocks.AIR, STEP.above());
		}

		helper.succeed();
	}

	@GameTest
	public void uprightSlabsOnlyLeadUpOnTheOpenSide(GameTestHelper helper) {
		Row(helper, Upright(Direction.WEST));
		helper.setBlock(EAST_SOURCE, Blocks.REDSTONE_BLOCK);
		AssertPower(helper, STEP.above(), 13);
		AssertPower(helper, STEP.west(), 12);
		helper.setBlock(EAST_SOURCE, Blocks.AIR);
		helper.setBlock(WEST_SOURCE, Blocks.REDSTONE_BLOCK);
		AssertPower(helper, STEP.above(), 13);
		AssertPower(helper, STEP.east(), 0);
		helper.succeed();
	}

	@GameTest
	public void twoUprightSlabsCarryNormalDust(GameTestHelper helper) {
		SharedSpace space = Row(helper, Upright(Direction.NORTH));
		space.Hold(Items.BIRCH_SLAB, 1);
		helper.assertTrue(space.ClickAt(STEP, Direction.SOUTH, new Vec3(0.5, 0.5, 0.5)).consumesAction(), "The second slab was rejected");
		AABB dust = Outline(helper, STEP.above());
		helper.assertTrue(dust.minZ < 0.5 && dust.maxZ > 0.5, "The dust still lies on one half: " + dust);
		AssertBothWays(helper);
		helper.succeed();
	}

	@GameTest
	public void theOrderOfPlacingDoesNotMatter(GameTestHelper helper) {
		SharedSpace space = new SharedSpace(helper);
		BuildFloor(helper);
		helper.setBlock(STEP, Blocks.STONE_SLAB);
		space.PutOn(Items.REDSTONE, STEP, Direction.UP);
		PutGroundDust(helper);
		AssertBothWays(helper);
		helper.setBlock(STEP.above(), Blocks.AIR);
		helper.assertBlockProperty(STEP.west(), RedstoneWireBlock.EAST, RedstoneSide.SIDE);
		space.PutOn(Items.REDSTONE, STEP, Direction.UP);
		AssertBothWays(helper);
		helper.succeed();
	}

	@GameTest
	public void upperSlabsOnlyLeadUp(GameTestHelper helper) {
		SharedSpace space = Row(helper, Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
		space.AssertHeight(STEP.above(), 0);
		helper.setBlock(WEST_SOURCE, Blocks.REDSTONE_BLOCK);
		AssertPower(helper, STEP.above(), 13);
		AssertPower(helper, STEP.east(), 0);
		helper.setBlock(WEST_SOURCE, Blocks.AIR);
		AssertPower(helper, STEP.above(), 0);
		helper.succeed();
	}

	@GameTest
	public void stairsLeadUpAndDown(GameTestHelper helper) {
		for (Direction facing : Direction.Plane.HORIZONTAL) {
			Row(helper, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, facing));
			AssertBothWays(helper);
			helper.setBlock(STEP, Blocks.AIR);
			helper.assertBlockPresent(Blocks.AIR, STEP.above());
		}

		helper.succeed();
	}

	@GameTest
	public void aStaircaseCountsOneStepPerStair(GameTestHelper helper) {
		SharedSpace space = new SharedSpace(helper);
		BuildFloor(helper);
		BlockState stair = Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST);
		for (int step = 0; step < 3; step++) {
			helper.setBlock(STEP.offset(step, step, 0), stair);
			space.PutOn(Items.REDSTONE, STEP.offset(step, step, 0), Direction.UP);
		}

		helper.setBlock(STEP.west(), Blocks.REDSTONE_WIRE);
		helper.setBlock(STEP.west(2), Blocks.REDSTONE_BLOCK);
		AssertPower(helper, STEP.west(), 15);
		AssertPower(helper, STEP.above(), 14);
		AssertPower(helper, STEP.offset(1, 2, 0), 13);
		AssertPower(helper, STEP.offset(2, 3, 0), 12);
		helper.setBlock(STEP.west(2), Blocks.AIR);
		AssertPower(helper, STEP.offset(2, 3, 0), 0);
		helper.setBlock(STEP.offset(3, 3, 0), Blocks.REDSTONE_BLOCK);
		AssertPower(helper, STEP.offset(2, 3, 0), 15);
		AssertPower(helper, STEP.west(), 12);
		helper.succeed();
	}

	@GameTest
	public void aBlockAboveCutsTheConnection(GameTestHelper helper) {
		Row(helper, Blocks.STONE_SLAB.defaultBlockState());
		helper.setBlock(STEP.west().above(), Blocks.STONE);
		helper.setBlock(EAST_SOURCE, Blocks.REDSTONE_BLOCK);
		AssertPower(helper, STEP.above(), 13);
		AssertPower(helper, STEP.west(), 0);
		helper.succeed();
	}

	@GameTest
	public void dustOnSlabsReachesFullBlocks(GameTestHelper helper) {
		SharedSpace space = Row(helper, Blocks.STONE_SLAB.defaultBlockState());
		helper.setBlock(STEP.east(), Blocks.STONE);
		space.PutOn(Items.REDSTONE, STEP.east(), Direction.UP);
		helper.setBlock(WEST_SOURCE, Blocks.REDSTONE_BLOCK);
		AssertPower(helper, STEP.above().east(), 12);
		AABB dust = Outline(helper, STEP.above());
		helper.assertTrue(dust.minY == -0.5 && dust.maxY >= 0.0, "The dust does not climb to the full block: " + dust);
		helper.succeed();
	}

	@GameTest
	public void hitboxesFollowTheSteps(GameTestHelper helper) {
		Row(helper, Blocks.STONE_SLAB.defaultBlockState());
		helper.assertValueEqual(Outline(helper, STEP.west()).maxY, 0.5, "height of the climb at a slab");
		helper.setBlock(STEP, Blocks.AIR);
		Row(helper, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
		AABB onStair = Outline(helper, STEP.above());
		helper.assertTrue(onStair.minY == -0.5 && onStair.maxY > 0.0, "The dust does not lie on both steps: " + onStair);
		helper.assertValueEqual(Outline(helper, STEP.east()).maxY, 1.0, "height of the climb behind a stair");
		helper.succeed();
	}

	/** Both evaluators must agree. This one is only used if the experiment is enabled, so it is called directly. */
	@GameTest
	public void theExperimentalCalculationWorksToo(GameTestHelper helper) {
		Row(helper, Blocks.STONE_SLAB.defaultBlockState());
		int silent = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;
		helper.getLevel().setBlock(helper.absolutePos(EAST_SOURCE), Blocks.REDSTONE_BLOCK.defaultBlockState(), silent);
		BlockPos start = helper.absolutePos(EAST_SOURCE.west());
		RedstoneWireBlock wire = (RedstoneWireBlock) Blocks.REDSTONE_WIRE;
		new ExperimentalRedstoneWireEvaluator(wire).updatePowerStrength(helper.getLevel(), start, helper.getLevel().getBlockState(start), null, false);
		AssertPower(helper, STEP.above(), 13);
		AssertPower(helper, STEP.west(2), 11);
		helper.succeed();
	}

	private static BlockState Upright(Direction facing) {
		return VerticalSlabs.FormOf(Blocks.OAK_SLAB).StateOf(Blocks.OAK_SLAB.defaultBlockState(), facing);
	}

	private static AABB Outline(GameTestHelper helper, BlockPos pos) {
		return helper.getBlockState(pos).getShape(helper.getLevel(), helper.absolutePos(pos)).bounds();
	}

	/** Sends a signal from one end of the row to the other, and then the other way. */
	private static void AssertBothWays(GameTestHelper helper) {
		helper.setBlock(WEST_SOURCE, Blocks.REDSTONE_BLOCK);
		AssertPowers(helper, 15, 14, 13, 12, 11);
		helper.setBlock(WEST_SOURCE, Blocks.AIR);
		AssertPowers(helper, 0, 0, 0, 0, 0);
		helper.setBlock(EAST_SOURCE, Blocks.REDSTONE_BLOCK);
		AssertPowers(helper, 11, 12, 13, 14, 15);
		helper.setBlock(EAST_SOURCE, Blocks.AIR);
		AssertPowers(helper, 0, 0, 0, 0, 0);
	}

	private static void AssertPowers(GameTestHelper helper, int... expected) {
		BlockPos[] row = {STEP.west(2), STEP.west(), STEP.above(), STEP.east(), STEP.east(2)};
		for (int index = 0; index < row.length; index++) {
			AssertPower(helper, row[index], expected[index]);
		}
	}

	private static void AssertPower(GameTestHelper helper, BlockPos pos, int expected) {
		helper.assertBlockPresent(Blocks.REDSTONE_WIRE, pos);
		helper.assertValueEqual(helper.getBlockState(pos).getValue(RedstoneWireBlock.POWER), expected, "power at " + pos);
	}

	private static void BuildFloor(GameTestHelper helper) {
		for (int x = 0; x <= 6; x++) {
			helper.setBlock(new BlockPos(x, LEVEL - 1, ROW), Blocks.STONE);
		}
	}

	private static void PutGroundDust(GameTestHelper helper) {
		for (int distance = 1; distance <= 2; distance++) {
			helper.setBlock(STEP.west(distance), Blocks.REDSTONE_WIRE);
			helper.setBlock(STEP.east(distance), Blocks.REDSTONE_WIRE);
		}
	}

	/** Builds a row of dust that crosses the block in the middle. */
	private static SharedSpace Row(GameTestHelper helper, BlockState step) {
		BuildFloor(helper);
		PutGroundDust(helper);
		helper.setBlock(STEP, step);
		SharedSpace space = new SharedSpace(helper);
		space.PutOn(Items.REDSTONE, STEP, Direction.UP);
		return space;
	}
}
