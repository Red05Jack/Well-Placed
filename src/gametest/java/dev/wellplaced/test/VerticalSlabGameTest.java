package dev.wellplaced.test;

import dev.wellplaced.part.PartFocus;
import dev.wellplaced.slab.VerticalMode;
import dev.wellplaced.slab.VerticalSlabBlock;
import dev.wellplaced.slab.VerticalSlabs;
import dev.wellplaced.WellPlaced;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.WeatheringCopperCollection;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

/** Tests upright slabs: placing, merging, mixing, and the behavior of the original slab. */
public class VerticalSlabGameTest {
	private static final BlockPos FLOOR = new BlockPos(3, 2, 3);
	private static final BlockPos POS = FLOOR.above();
	private static final String OAK = "oak";

	@GameTest
	public void everySlabHasAForm(GameTestHelper helper) {
		int count = 0;
		for (Block block : BuiltInRegistries.BLOCK) {
			if (block instanceof SlabBlock) {
				VerticalSlabBlock form = VerticalSlabs.FormOf(block);
				helper.assertTrue(form != null, "No upright form of " + block);
				helper.assertTrue(form.defaultMapColor() == block.defaultMapColor(), "Another map color than " + block);
				helper.assertValueEqual(form.defaultDestroyTime(), block.defaultDestroyTime(), "hardness of " + block);
				helper.assertValueEqual(form.asItem(), block.asItem(), "item of " + block);
				helper.assertValueEqual(form.getDescriptionId(), block.getDescriptionId(), "name of " + block);
				BuiltInRegistries.BLOCK.wrapAsHolder(block).tags().forEach(tag ->
					helper.assertTrue(form.defaultBlockState().is(tag), form + " is not in " + tag)
				);
				count++;
			}
		}

		helper.assertTrue(BuiltInRegistries.BLOCK.containsKey(WellPlaced.Id("minecraft/" + OAK + "_vertical_slab")), "The name has changed");
		WellPlaced.LOGGER.info("{} slabs have an upright form", count);
		helper.succeed();
	}

	@GameTest
	public void theClickDecidesTheSide(GameTestHelper helper) {
		SharedSpace space = Upright(helper);
		AssertSide(helper, space, Direction.UP, 0.5, 0.1, Direction.NORTH);
		AssertSide(helper, space, Direction.UP, 0.9, 0.5, Direction.EAST);
		AssertSide(helper, space, Direction.UP, 0.4, 0.8, Direction.SOUTH);
		AssertSide(helper, space, Direction.UP, 0.1, 0.4, Direction.WEST);
		helper.setBlock(FLOOR.north(), Blocks.AIR);
		space.MustPut(Items.OAK_SLAB, FLOOR, Direction.EAST, 0.5, 0.5);
		AssertFacing(helper, FLOOR.east(), Direction.WEST);
		space.MustPut(Items.OAK_SLAB, FLOOR, Direction.WEST, 0.1, 0.5);
		AssertFacing(helper, FLOOR.west(), Direction.NORTH);
		space.MustPut(Items.OAK_SLAB, FLOOR, Direction.SOUTH, 0.9, 0.5);
		AssertFacing(helper, FLOOR.south(), Direction.EAST);
		helper.succeed();
	}

	@GameTest
	public void lyingSlabsStayNormal(GameTestHelper helper) {
		SharedSpace space = Upright(helper);
		VerticalMode.Set(space.Player(), false);
		space.MustPut(Items.OAK_SLAB, FLOOR, Direction.UP, 0.5, 0.1);
		helper.assertBlockPresent(Blocks.OAK_SLAB, POS);
		helper.succeed();
	}

	@GameTest
	public void wallsContinueStraight(GameTestHelper helper) {
		SharedSpace space = Upright(helper);
		space.MustPut(Items.OAK_SLAB, FLOOR, Direction.UP, 0.5, 0.1);
		helper.setBlock(FLOOR.east(), Blocks.STONE);
		space.Hold(Items.STONE_SLAB, 1);
		helper.assertTrue(space.ClickAt(POS, Direction.EAST, new Vec3(1.0, 0.5, 0.2)).consumesAction(), "No slab at the end of the wall");
		AssertFacing(helper, POS.east(), Direction.NORTH);
		space.Hold(Items.STONE_SLAB, 1);
		helper.assertTrue(space.ClickAt(POS, Direction.UP, new Vec3(0.9, 1.0, 0.3)).consumesAction(), "No slab on the wall");
		AssertFacing(helper, POS.above(), Direction.NORTH);
		helper.succeed();
	}

	@GameTest
	public void equalHalvesBecomeANormalBlock(GameTestHelper helper) {
		SharedSpace space = Upright(helper);
		for (boolean isUpright : new boolean[] {true, false}) {
			VerticalMode.Set(space.Player(), true);
			space.MustPut(Items.OAK_SLAB, FLOOR, Direction.UP, 0.5, 0.1);
			VerticalMode.Set(space.Player(), isUpright);
			space.Hold(Items.OAK_SLAB, 1);
			helper.assertTrue(space.ClickAt(POS, Direction.SOUTH, new Vec3(0.5, 0.5, 0.5)).consumesAction(), "No second half");
			helper.assertBlockPresent(Blocks.OAK_SLAB, POS);
			helper.assertBlockProperty(POS, SlabBlock.TYPE, SlabType.DOUBLE);
			helper.assertTrue(space.Cell(POS).IsEmpty(), "A normal block has data");
			helper.setBlock(POS, Blocks.AIR);
		}

		helper.succeed();
	}

	@GameTest
	public void twoMaterialsShareABlock(GameTestHelper helper) {
		SharedSpace space = Upright(helper);
		space.MustPut(Items.OAK_SLAB, FLOOR, Direction.UP, 0.5, 0.1);
		space.Hold(Items.STONE_SLAB, 1);
		helper.assertTrue(space.ClickAt(POS, Direction.SOUTH, new Vec3(0.5, 0.5, 0.5)).consumesAction(), "No second material");
		Block stone = VerticalSlabs.FormOf(Blocks.STONE_SLAB);
		Block oak = VerticalSlabs.FormOf(Blocks.OAK_SLAB);
		helper.assertTrue(space.IsPart(POS, stone), "The second half is not a part");
		helper.assertValueEqual(space.State(POS, stone).getValue(VerticalSlabBlock.FACING), Direction.SOUTH, "side of the second half");
		space.Hold(Items.BIRCH_SLAB, 1);
		space.ClickAt(POS, Direction.SOUTH, new Vec3(0.5, 0.5, 1.0));
		helper.assertBlockPresent(VerticalSlabs.FormOf(Blocks.BIRCH_SLAB), POS.south());
		space.Mine(POS, oak);
		helper.assertBlockPresent(stone, POS);
		helper.assertTrue(space.Cell(POS).IsEmpty(), "The remaining half is not a normal block");
		space.AssertDropped(1);
		space.Mine(POS, stone);
		helper.assertBlockPresent(Blocks.AIR, POS);
		space.AssertDropped(2);
		helper.succeed();
	}

	@GameTest
	public void sneakingMixesLyingSlabs(GameTestHelper helper) {
		SharedSpace space = Upright(helper);
		helper.setBlock(POS, Blocks.STONE_SLAB);
		space.Hold(Items.OAK_SLAB, 1);
		helper.assertTrue(space.ClickAt(POS, Direction.UP, new Vec3(0.5, 0.5, 0.1)).consumesAction(), "No upright slab on the lying one");
		AssertFacing(helper, POS.above(), Direction.NORTH);
		space.AssertHeight(POS.above(), -8);
		space.Hold(Items.OAK_SLAB, 1);
		helper.assertTrue(space.ClickAt(POS.above(), Direction.UP, new Vec3(0.5, 0.5, 0.2)).consumesAction(), "No second row");
		space.AssertHeight(POS.above(2), -8);
		helper.setBlock(POS.above(), Blocks.AIR);
		helper.setBlock(POS.above(2), Blocks.AIR);
		space.Player().setShiftKeyDown(true);
		space.Hold(Items.OAK_SLAB, 1);
		helper.assertTrue(space.ClickAt(POS, Direction.UP, new Vec3(0.5, 0.5, 0.1)).consumesAction(), "No mixed slab");
		helper.assertTrue(space.IsPart(POS, Blocks.OAK_SLAB), "The slabs do not share the block");
		helper.succeed();
	}

	@GameTest
	public void aLoweredHalfStaysLowWhenItIsFilled(GameTestHelper helper) {
		SharedSpace space = Upright(helper);
		helper.setBlock(POS, Blocks.STONE_SLAB);
		space.Hold(Items.OAK_SLAB, 1);
		space.ClickAt(POS, Direction.UP, new Vec3(0.5, 0.5, 0.1));
		space.Hold(Items.OAK_SLAB, 1);
		helper.assertTrue(space.ClickAt(POS.above(), Direction.SOUTH, new Vec3(0.5, 0.25, 0.5)).consumesAction(), "No second half");
		helper.assertBlockProperty(POS.above(), SlabBlock.TYPE, SlabType.DOUBLE);
		space.AssertHeight(POS.above(), -8);
		helper.succeed();
	}

	@GameTest
	public void twoSmallBlocksFitNextToIt(GameTestHelper helper) {
		SharedSpace space = Upright(helper);
		space.MustPut(Items.OAK_SLAB, FLOOR, Direction.UP, 0.5, 0.1);
		space.MustPut(Items.FLOWER_POT, FLOOR, Direction.UP, 0.2, 0.8);
		space.Hold(Items.STONE_BUTTON, 1);
		helper.assertTrue(space.ClickAt(POS, Direction.SOUTH, new Vec3(0.8, 0.3, 0.5)).consumesAction(), "No button on the open side");
		helper.assertValueEqual(space.Cell(POS).Parts().size(), 2, "blocks in the open half");
		helper.assertTrue(space.Find(POS, Blocks.STONE_BUTTON).Bounds().minZ >= 0.5, "The button is inside of the slab");
		helper.assertTrue(!space.Put(Items.FLOWER_POT, FLOOR, Direction.UP, 0.5, 0.8).consumesAction(), "A third block was accepted");
		for (double x : new double[] {0.1, 0.9, 0.5}) {
			space.Hold(Items.TORCH, 1);
			space.ClickAt(POS, Direction.UP, new Vec3(x, 1.0, 0.25));
		}

		space.AssertCount(POS.above(), 2, "blocks on the top edge");
		space.Mine(POS, VerticalSlabs.FormOf(Blocks.OAK_SLAB));
		space.AssertCount(POS, 1, "blocks that do not need the slab");
		space.AssertCount(POS.above(), 0, "blocks without their edge");
		space.AssertDropped(4);
		helper.succeed();
	}

	@GameTest
	public void copperBehavesLikeCopper(GameTestHelper helper) {
		SharedSpace space = Upright(helper);
		WeatheringCopperCollection<Block> slabs = Blocks.CUT_COPPER_SLAB;
		Block fresh = slabs.weathering().unaffected();
		Block exposed = slabs.weathering().exposed();
		space.MustPut(fresh.asItem(), FLOOR, Direction.UP, 0.5, 0.1);
		Oxidize(helper, space, fresh, exposed);
		AssertFacing(helper, POS, Direction.NORTH);
		space.Hold(Items.HONEYCOMB, 1);
		space.ClickAt(POS, Direction.SOUTH, new Vec3(0.5, 0.5, 0.5));
		helper.assertBlockPresent(VerticalSlabs.FormOf(slabs.waxed().exposed()), POS);
		space.Hold(Items.IRON_AXE, 1);
		space.ClickAt(POS, Direction.SOUTH, new Vec3(0.5, 0.5, 0.5));
		helper.assertBlockPresent(VerticalSlabs.FormOf(exposed), POS);
		space.ClickAt(POS, Direction.SOUTH, new Vec3(0.5, 0.5, 0.5));
		helper.assertBlockPresent(VerticalSlabs.FormOf(fresh), POS);
		AssertFacing(helper, POS, Direction.NORTH);
		helper.succeed();
	}

	@GameTest
	public void copperAlsoOxidizesAsTheSecondHalf(GameTestHelper helper) {
		SharedSpace space = Upright(helper);
		Block fresh = Blocks.CUT_COPPER_SLAB.weathering().unaffected();
		Block exposed = Blocks.CUT_COPPER_SLAB.weathering().exposed();
		space.MustPut(Items.OAK_SLAB, FLOOR, Direction.UP, 0.5, 0.1);
		space.Hold(fresh.asItem(), 1);
		space.ClickAt(POS, Direction.SOUTH, new Vec3(0.5, 0.5, 0.5));
		Oxidize(helper, space, fresh, exposed);
		helper.assertValueEqual(space.State(POS, VerticalSlabs.FormOf(exposed)).getValue(VerticalSlabBlock.FACING), Direction.SOUTH, "side");
		helper.assertBlockPresent(VerticalSlabs.FormOf(Blocks.OAK_SLAB), POS);
		space.AssertDropped(0);
		helper.succeed();
	}

	@GameTest
	public void loweredBlocksStayLowWhenTheyChange(GameTestHelper helper) {
		SharedSpace space = Upright(helper);
		helper.setBlock(POS, Blocks.STONE_SLAB);
		space.PutOn(Items.OAK_LOG, POS, Direction.UP);
		space.AssertHeight(POS.above(), -8);
		space.Hold(Items.IRON_AXE, 1);
		space.ClickAt(POS.above(), Direction.SOUTH, new Vec3(0.5, 0.0, 1.0));
		helper.assertBlockPresent(Blocks.STRIPPED_OAK_LOG, POS.above());
		space.AssertHeight(POS.above(), -8);
		helper.succeed();
	}

	@GameTest
	public void waterStandsInTheOpenHalf(GameTestHelper helper) {
		SharedSpace space = Upright(helper);
		space.MustPut(Items.OAK_SLAB, FLOOR, Direction.UP, 0.5, 0.1);
		BlockState slab = helper.getBlockState(POS);
		BlockPos absolute = helper.absolutePos(POS);
		LiquidBlockContainer container = (LiquidBlockContainer) slab.getBlock();
		helper.assertTrue(container.placeLiquid(helper.getLevel(), absolute, slab, Fluids.WATER.getSource()), "No water");
		helper.assertBlockProperty(POS, VerticalSlabBlock.WATERLOGGED, true);
		space.Hold(Items.STONE_SLAB, 1);
		helper.assertTrue(space.ClickAt(POS, Direction.SOUTH, new Vec3(0.5, 0.5, 0.5)).consumesAction(), "No second half");
		helper.assertBlockProperty(POS, VerticalSlabBlock.WATERLOGGED, false);
		helper.assertTrue(
			!container.canPlaceLiquid(null, helper.getLevel(), absolute, helper.getBlockState(POS), Fluids.WATER.getSource()), "Water fits into a full block"
		);
		helper.succeed();
	}

	@GameTest
	public void pistonsAndFramesKnowUprightSlabs(GameTestHelper helper) {
		SharedSpace space = Upright(helper);
		space.MustPut(Items.OAK_SLAB, FLOOR, Direction.UP, 0.5, 0.1);
		space.Hold(Items.ITEM_FRAME, 1);
		helper.assertTrue(space.ClickAt(POS, Direction.SOUTH, new Vec3(0.5, 0.5, 0.5)).consumesAction(), "No frame on the open side");
		ItemFrame frame = helper.getEntities(EntityTypes.ITEM_FRAME).getFirst();
		double front = frame.getBoundingBox().minZ - helper.absolutePos(POS).getZ();
		helper.assertTrue(Math.abs(front - 0.5) < 0.01, "The frame starts at " + front);
		frame.discard();
		helper.setBlock(POS, Blocks.STONE_SLAB);
		space.Hold(Items.OAK_SLAB, 1);
		space.ClickAt(POS, Direction.UP, new Vec3(0.5, 0.5, 0.1));
		space.AssertHeight(POS.above(), -8);
		space.Hold(Items.ITEM_FRAME, 1);
		space.ClickAt(POS.above(), Direction.SOUTH, new Vec3(0.5, 0.0, 0.5));
		Vec3 corner = helper.getEntities(EntityTypes.ITEM_FRAME).getFirst().getBoundingBox().getMinPosition().subtract(Vec3.atLowerCornerOf(helper.absolutePos(POS.above())));
		helper.assertTrue(Math.abs(corner.z - 0.5) < 0.01 && corner.y < 0.0, "The frame on the lowered slab starts at " + corner);
		space.PutOn(Items.STONE, POS.above(), Direction.UP);
		space.AssertHeight(POS.above(2), -8);
		helper.succeed();
	}

	private static void Oxidize(GameTestHelper helper, SharedSpace space, Block from, Block to) {
		BlockPos pos = helper.absolutePos(POS);
		RandomSource random = RandomSource.create(1L);
		for (int tick = 0; tick < 20000 && space.Main(POS).getBlock() != VerticalSlabs.FormOf(to) && !space.IsPart(POS, VerticalSlabs.FormOf(to)); tick++) {
			helper.getLevel().getBlockState(pos).randomTick(helper.getLevel(), pos, random);
			PartFocus.ForEach(helper.getLevel(), pos, space.Cell(POS).Parts(), state -> state.randomTick(helper.getLevel(), pos, random));
		}

		helper.assertTrue(space.Main(POS).is(VerticalSlabs.FormOf(to)) || space.IsPart(POS, VerticalSlabs.FormOf(to)), from + " did not oxidize");
	}

	private static void AssertSide(GameTestHelper helper, SharedSpace space, Direction face, double u, double v, Direction expected) {
		space.MustPut(Items.OAK_SLAB, FLOOR, face, u, v);
		AssertFacing(helper, POS, expected);
		helper.setBlock(POS, Blocks.AIR);
	}

	private static void AssertFacing(GameTestHelper helper, BlockPos pos, Direction expected) {
		helper.assertTrue(helper.getBlockState(pos).getBlock() instanceof VerticalSlabBlock, "No upright slab but " + helper.getBlockState(pos));
		helper.assertBlockProperty(pos, VerticalSlabBlock.FACING, expected);
	}

	/** Returns a space above a stone floor and a player who places slabs upright. */
	private static SharedSpace Upright(GameTestHelper helper) {
		helper.setBlock(FLOOR, Blocks.STONE);
		SharedSpace space = new SharedSpace(helper);
		VerticalMode.Set(space.Player(), true);
		return space;
	}
}
