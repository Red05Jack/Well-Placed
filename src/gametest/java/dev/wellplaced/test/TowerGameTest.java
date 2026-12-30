package dev.wellplaced.test;

import dev.wellplaced.part.Part;
import dev.wellplaced.slab.VerticalSlabs;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Tests blocks that stand on each other, and levers, on slabs and stairs. */
public class TowerGameTest {
	private static final BlockPos BASE = new BlockPos(3, 4, 3);
	private static final BlockPos NEXT = BASE.above();
	private static final BlockState UPPER_SLAB = Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
	private static final BlockState UPPER_STAIR = Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.HALF, Half.TOP);
	private static final double STEP = 0.75;

	@GameTest
	public void towersStandOnSlabsAndStairs(GameTestHelper helper) {
		for (BlockState base : List.of(Blocks.STONE_SLAB.defaultBlockState(), Blocks.OAK_STAIRS.defaultBlockState())) {
			SharedSpace space = On(helper, base);
			AssertTower(helper, space, Direction.UP, Blocks.IRON_CHAIN, Blocks.LANTERN);
			Collapse(helper, space, Direction.UP);
			AssertTower(helper, space, Direction.UP, Blocks.END_ROD, Blocks.TORCH);
			Collapse(helper, space, Direction.UP);
		}

		helper.succeed();
	}

	@GameTest
	public void towersHangFromSlabsAndStairs(GameTestHelper helper) {
		for (BlockState base : List.of(UPPER_SLAB, UPPER_STAIR)) {
			SharedSpace space = On(helper, base);
			AssertTower(helper, space, Direction.DOWN, Blocks.IRON_CHAIN, Blocks.LANTERN);
			Collapse(helper, space, Direction.DOWN);
		}

		helper.succeed();
	}

	@GameTest
	public void everythingStandsOnFencesWithoutAGap(GameTestHelper helper) {
		SharedSpace space = On(helper, Blocks.STONE_SLAB.defaultBlockState());
		for (Item post : List.of(Items.OAK_FENCE, Items.COBBLESTONE_WALL)) {
			for (Item item : List.of(Items.OAK_FENCE, Items.TORCH, Items.LANTERN, Items.STONE, Items.OAK_SLAB, Items.IRON_CHAIN)) {
				Clear(space);
				helper.setBlock(BASE, Blocks.STONE_SLAB);
				space.PutOn(post, BASE, Direction.UP);
				space.AssertHeight(NEXT, -8);
				space.PutOn(item, NEXT, Direction.UP);
				helper.assertValueEqual(space.Cell(NEXT.above()).MainShift(), new Vec3i(0, -8, 0), item + " on " + post);
			}
		}

		helper.succeed();
	}

	@GameTest
	public void largeBlocksStandOnChains(GameTestHelper helper) {
		for (Item item : List.of(Items.STONE, Items.OAK_FENCE)) {
			SharedSpace space = On(helper, Blocks.STONE_SLAB.defaultBlockState());
			Put(helper, space, BASE, Items.IRON_CHAIN, new Vec3(0.5, 0.5, 0.5), Direction.UP);
			PutOnEnd(helper, space, BASE, Blocks.IRON_CHAIN, item, Direction.UP);
			helper.assertValueEqual(space.Cell(NEXT).MainShift(), new Vec3i(0, 8, 0), "place of " + item);
		}

		SharedSpace space = On(helper, Blocks.OAK_STAIRS.defaultBlockState());
		Put(helper, space, BASE, Items.IRON_CHAIN, new Vec3(0.5, 0.5, STEP), Direction.UP);
		PutOnEnd(helper, space, BASE, Blocks.IRON_CHAIN, Items.OAK_FENCE, Direction.UP);
		helper.assertValueEqual(space.Cell(NEXT).MainShift(), space.Find(BASE, Blocks.IRON_CHAIN).shift(), "place of the fence on the chain");
		helper.succeed();
	}

	@GameTest
	public void leversOnStepsLieLengthwise(GameTestHelper helper) {
		for (Direction facing : Direction.Plane.HORIZONTAL) {
			for (float turn : new float[] {0.0F, 90.0F}) {
				for (boolean isUpper : new boolean[] {false, true}) {
					BlockState stair = (isUpper ? UPPER_STAIR : Blocks.OAK_STAIRS.defaultBlockState()).setValue(StairBlock.FACING, facing);
					SharedSpace space = On(helper, stair);
					space.Player().setYRot(turn);
					Vec3 open = new Vec3(0.5, 0.5, 0.5).subtract(facing.getUnitVec3().scale(0.25));
					Put(helper, space, BASE, Items.LEVER, open, isUpper ? Direction.DOWN : Direction.UP);
					AssertLongAlong(helper, Bounds(space, BASE), facing.getClockWise().getAxis(), "on " + stair);
				}
			}
		}

		helper.succeed();
	}

	@GameTest
	public void leversOnSidesLieLengthwise(GameTestHelper helper) {
		for (Direction side : Direction.Plane.HORIZONTAL) {
			for (BlockState slab : List.of(Blocks.STONE_SLAB.defaultBlockState(), UPPER_SLAB)) {
				SharedSpace space = On(helper, slab);
				double height = slab == UPPER_SLAB ? 0.75 : 0.25;
				Vec3 click = new Vec3(0.5, height, 0.5).add(side.getUnitVec3().scale(0.5));
				Put(helper, space, BASE, Items.LEVER, click, side);
				BlockPos pos = BASE.relative(side);
				AABB lever = Bounds(space, pos);
				AssertLongAlong(helper, lever, side.getClockWise().getAxis(), "on the side " + side);
				helper.assertTrue(lever.minY >= height - 0.25 && lever.maxY <= height + 0.25, "The lever is higher than the slab: " + lever);

				space.Use(pos, Blocks.LEVER);
				helper.assertTrue(helper.getBlockState(pos).getValue(LeverBlock.POWERED), "The lever does not work");
				AssertLongAlong(helper, Bounds(space, pos), side.getClockWise().getAxis(), "after a click");
				helper.setBlock(BASE, Blocks.AIR);
				helper.assertBlockPresent(Blocks.AIR, pos);
			}
		}

		helper.succeed();
	}

	@GameTest
	public void leversOnUprightSlabsLieLengthwise(GameTestHelper helper) {
		for (Direction facing : Direction.Plane.HORIZONTAL) {
			SharedSpace space = On(helper, VerticalSlabs.FormOf(Blocks.OAK_SLAB).StateOf(Blocks.OAK_SLAB.defaultBlockState(), facing));
			space.Player().setYRot(facing.toYRot());
			Vec3 top = new Vec3(0.5, 1.0, 0.5).add(facing.getUnitVec3().scale(0.25));
			Put(helper, space, BASE, Items.LEVER, top, Direction.UP);
			AssertLongAlong(helper, Bounds(space, NEXT), facing.getClockWise().getAxis(), "on the upright slab");
		}

		helper.succeed();
	}

	private static SharedSpace On(GameTestHelper helper, BlockState base) {
		SharedSpace space = new SharedSpace(helper);
		Clear(space);
		helper.setBlock(BASE, base);
		return space;
	}

	private static void Clear(SharedSpace space) {
		for (BlockPos pos : BlockPos.betweenClosed(BASE.offset(-1, -3, -1), BASE.offset(1, 3, 1))) {
			space.Clear(pos.immutable());
		}
	}

	/** Builds two pillars and a block at the end, all in line and without gaps. */
	private static void AssertTower(GameTestHelper helper, SharedSpace space, Direction up, Block pillar, Block end) {
		Put(helper, space, BASE, pillar.asItem(), new Vec3(0.5, 0.5, STEP), up);
		Vec3i shift = space.Find(BASE, pillar).shift();
		helper.assertValueEqual(shift.getY(), up.getStepY() * 8, "height of the first " + pillar);
		PutOnEnd(helper, space, BASE, pillar, pillar.asItem(), up);
		PutOnEnd(helper, space, BASE.relative(up), pillar, end.asItem(), up);
		helper.assertValueEqual(space.Find(BASE.relative(up), pillar).shift(), shift, "place of the second " + pillar);
		helper.assertValueEqual(space.Find(BASE.relative(up, 2), end).shift(), shift, "place of " + end);
	}

	/** Removes the lowest pillar, so the rest has to drop exactly once. */
	private static void Collapse(GameTestHelper helper, SharedSpace space, Direction up) {
		Part first = space.Items(BASE).getFirst();
		int before = space.Dropped();
		boolean isCarried = !first.state().is(Blocks.END_ROD) && !first.state().is(Blocks.IRON_CHAIN);
		helper.assertFalse(isCarried, "Unexpected pillar " + first);
		space.Mine(BASE, first.state().getBlock());
		space.AssertCount(BASE, 0, "pillars after mining");
		space.AssertCount(BASE.relative(up), 1, "Pillars that need no support stay");
		space.Mine(BASE.relative(up), first.state().getBlock());
		helper.assertBlockPresent(Blocks.AIR, BASE.relative(up, 2));
		helper.assertTrue(space.Cell(BASE.relative(up, 2)).IsEmpty(), "Data remains");
		helper.assertValueEqual(space.Dropped() - before, 3, "dropped items");
	}

	private static void PutOnEnd(GameTestHelper helper, SharedSpace space, BlockPos pos, Block carrier, Item item, Direction face) {
		space.Hold(item, 1);
		InteractionResult result = space.ClickItem(pos, carrier, face);
		helper.assertTrue(result.consumesAction(), item + " was not placed on " + carrier);
	}

	private static void Put(GameTestHelper helper, SharedSpace space, BlockPos pos, Item item, Vec3 click, Direction face) {
		space.Hold(item, 1);
		helper.assertTrue(space.ClickAt(pos, face, click).consumesAction(), item + " was not placed at " + click);
	}

	private static AABB Bounds(SharedSpace space, BlockPos pos) {
		return space.Cell(pos).Main() != null ? space.Cell(pos).Main().Bounds() : space.Find(pos, Blocks.LEVER).Bounds();
	}

	private static void AssertLongAlong(GameTestHelper helper, AABB box, Direction.Axis axis, String place) {
		double along = box.max(axis) - box.min(axis);
		Direction.Axis across = axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
		boolean isLong = along >= box.max(across) - box.min(across) && along >= 0.5 - 1.0E-6;
		helper.assertTrue(isLong, "The lever does not lie along " + axis + " " + place + ": " + box);
	}
}
