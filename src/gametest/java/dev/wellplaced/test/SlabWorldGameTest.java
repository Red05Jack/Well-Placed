package dev.wellplaced.test;

import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

/** Tests how pistons, entities, weather, and buckets treat blocks on slabs. */
public class SlabWorldGameTest {
	private static final BlockPos SUPPORT = new BlockPos(3, 3, 3);
	private static final BlockPos TOP = SUPPORT.above();
	private static final double HALF = 0.5;

	@GameTest(maxTicks = 60)
	public void aPistonTakesHeightAndParts(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper);
		Put(space, Items.STONE, SUPPORT, Direction.UP);
		Put(space, Items.END_ROD, TOP, Direction.UP);
		Put(space, Items.CANDLE, TOP, Direction.UP);
		space.AssertCount(TOP, 2, "blocks on the lowered block");
		BlockPos piston = TOP.west();
		helper.setBlock(piston, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
		helper.setBlock(piston.above(), Blocks.REDSTONE_BLOCK);
		helper.succeedWhen(() -> {
			helper.assertBlockPresent(Blocks.STONE, TOP.east());
			helper.assertValueEqual(space.Cell(TOP.east()).MainShift(), new Vec3i(0, -8, 0), "height after the push");
			helper.assertTrue(space.IsPart(TOP.east(), Blocks.END_ROD), "The end rod did not move along");
			helper.assertTrue(!space.IsPart(TOP.east(), Blocks.CANDLE), "Pistons destroy candles");
			helper.assertTrue(space.Cell(TOP).Parts().isEmpty(), "Something remains at the old place");
			space.AssertDropped(1);
		});
	}

	@GameTest(maxTicks = 60)
	public void aStickyPistonOnASlabPullsBack(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper);
		helper.setBlock(SUPPORT.east(), Blocks.STONE_SLAB);
		helper.setBlock(SUPPORT.west(), Blocks.STONE_SLAB);
		space.Player().snapTo(space.Player().position(), 90.0F, 0.0F);
		space.Player().setYHeadRot(90.0F);
		Put(space, Items.STICKY_PISTON, SUPPORT.west(), Direction.UP);
		helper.assertBlockProperty(TOP.west(), PistonBaseBlock.FACING, Direction.EAST);
		Put(space, Items.STONE, SUPPORT, Direction.UP);
		helper.setBlock(TOP.west(2), Blocks.REDSTONE_BLOCK);
		helper.runAfterDelay(10, () -> {
			helper.assertBlockPresent(Blocks.STONE, TOP.east());
			helper.assertBlockPresent(Blocks.PISTON_HEAD, TOP);
			helper.assertValueEqual(space.Cell(TOP).MainShift().getY(), -8, "height of the piston head");
			helper.setBlock(TOP.west(2), Blocks.AIR);
		});
		helper.runAfterDelay(20, () -> {
			for (BlockPos pos : List.of(TOP, TOP.west())) {
				helper.assertValueEqual(space.Cell(pos).MainShift().getY(), -8, "height at the end of " + space.Main(pos));
			}

			helper.assertBlockPresent(Blocks.STONE, TOP);
			helper.assertTrue(space.Cell(TOP.east()).IsEmpty(), "Something remains where the block was");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 30)
	public void pistonsNeverPushBlocksIntoEachOther(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper);
		Put(space, Items.STONE, SUPPORT, Direction.UP);
		helper.setBlock(SUPPORT.east(), Blocks.STONE);
		helper.setBlock(TOP.west(), Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
		helper.setBlock(TOP.west().above(), Blocks.REDSTONE_BLOCK);
		helper.runAfterDelay(10, () -> {
			helper.assertBlockPresent(Blocks.STONE, TOP);
			helper.assertBlockProperty(TOP.west(), PistonBaseBlock.EXTENDED, false);
			helper.succeed();
		});
	}

	@GameTest
	public void waterGoesAboveATopSlab(GameTestHelper helper) {
		SharedSpace space = new SharedSpace(helper);
		helper.setBlock(SUPPORT, Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
		LookDown(helper, space);
		space.Hold(Items.WATER_BUCKET, 1).use(helper.getLevel(), space.Player(), InteractionHand.MAIN_HAND);
		helper.assertBlockPresent(Blocks.WATER, TOP);
		helper.assertBlockProperty(SUPPORT, SlabBlock.WATERLOGGED, false);
		helper.setBlock(TOP, Blocks.AIR);
		space.Player().setShiftKeyDown(true);
		space.Hold(Items.WATER_BUCKET, 1).use(helper.getLevel(), space.Player(), InteractionHand.MAIN_HAND);
		helper.assertBlockPresent(Blocks.AIR, TOP);
		helper.assertBlockProperty(SUPPORT, SlabBlock.WATERLOGGED, true);
		helper.setBlock(SUPPORT, Blocks.AIR);
		helper.succeed();
	}

	@GameTest(padding = 16, skyAccess = true)
	public void snowLiesOnLoweredBlocks(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper);
		Put(space, Items.SNOW, SUPPORT, Direction.UP);
		space.AssertHeight(TOP, -8);
		Put(space, Items.SNOW, TOP, Direction.UP);
		helper.assertBlockProperty(TOP, SnowLayerBlock.LAYERS, 2);
		space.AssertHeight(TOP, -8);
		helper.setBlock(TOP, Blocks.AIR);
		Put(space, Items.STONE, SUPPORT, Direction.UP);
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(TOP);
		level.getServer().getCommands().performPrefixedCommand(
			level.getServer().createCommandSourceStack().withSuppressedOutput(),
			"fillbiome %1$d %2$d %3$d %1$d %4$d %3$d minecraft:snowy_plains".formatted(pos.getX(), pos.getY() - 4, pos.getZ(), pos.getY() + 4)
		);
		float rain = level.getRainLevel(1.0F);
		level.setRainLevel(1.0F);
		level.tickPrecipitation(pos);
		level.setRainLevel(rain);
		helper.assertBlockPresent(Blocks.SNOW, TOP.above());
		space.AssertHeight(TOP.above(), -8);
		helper.succeed();
	}

	@GameTest(maxTicks = 200)
	public void aMinecartRidesUpAHalfStep(GameTestHelper helper) {
		SharedSpace space = new SharedSpace(helper);
		BlockPos start = new BlockPos(1, 3, 3);
		for (int x = 1; x <= 6; x++) {
			helper.setBlock(new BlockPos(x, 2, 3), Blocks.STONE);
			if (x >= 3) {
				helper.setBlock(new BlockPos(x, 3, 3), Blocks.STONE_SLAB);
				Put(space, Items.RAIL, new BlockPos(x, 3, 3), Direction.UP);
			}
		}

		for (int x = 1; x <= 2; x++) {
			Put(space, Items.RAIL, new BlockPos(x, 2, 3), Direction.UP);
		}

		helper.setBlock(new BlockPos(7, 4, 3), Blocks.STONE);
		space.AssertDropped(0);
		helper.setBlock(new BlockPos(2, 3, 2), Blocks.STONE);
		helper.setBlock(new BlockPos(2, 3, 2), Blocks.AIR);
		helper.assertBlockProperty(new BlockPos(2, 3, 3), RailBlock.SHAPE, RailShape.ASCENDING_EAST);
		space.AssertDropped(0);
		AbstractMinecart cart = helper.spawn(EntityTypes.MINECART, start);
		cart.setDeltaMovement(0.4, 0.0, 0.0);
		double rail = helper.absolutePos(new BlockPos(5, 4, 3)).getY() - HALF + 0.0625;
		helper.succeedWhen(() -> {
			helper.assertTrue(cart.blockPosition().getX() >= helper.absolutePos(new BlockPos(5, 0, 0)).getX(), "The minecart did not arrive");
			helper.assertTrue(Math.abs(cart.getY() - rail) < 1.0E-3, "The minecart is at " + cart.getY() + " instead of " + rail);
		});
	}

	@GameTest
	public void railsLeadFromSlabsToFullBlocks(GameTestHelper helper) {
		SharedSpace space = new SharedSpace(helper);
		for (int x = 2; x <= 6; x++) {
			helper.setBlock(new BlockPos(x, 3, 3), x < 5 ? Blocks.STONE_SLAB : Blocks.STONE);
		}

		helper.setBlock(new BlockPos(1, 2, 3), Blocks.STONE);
		helper.setBlock(new BlockPos(0, 2, 3), Blocks.STONE);
		for (int x : new int[] {2, 3, 4, 5, 6, 1, 0}) {
			Put(space, Items.RAIL, new BlockPos(x, x < 2 ? 2 : 3, 3), Direction.UP);
			space.AssertDropped(0);
			helper.assertBlockPresent(Blocks.RAIL, new BlockPos(x, x < 2 ? 3 : 4, 3));
		}

		helper.succeed();
	}

	@GameTest
	public void framesAndPaintingsTouchTheirBlock(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper);
		Put(space, Items.ITEM_FRAME, SUPPORT, Direction.UP);
		ItemFrame flat = helper.findOneEntity(EntityTypes.ITEM_FRAME);
		double surface = helper.absolutePos(SUPPORT).getY() + HALF;
		helper.assertTrue(Math.abs(flat.getBoundingBox().minY - surface) < 1.0E-3, "The frame floats at " + flat.getBoundingBox());
		helper.assertTrue(flat.survives(), "The frame on the slab would drop");
		flat.discard();
		Put(space, Items.STONE, SUPPORT, Direction.UP);
		double middle = helper.absolutePos(TOP).getY();
		space.Hold(Items.PAINTING, 1);
		helper.assertTrue(space.ClickAt(TOP, Direction.SOUTH, new Vec3(0.5, -0.2, 1.0)).consumesAction(), "No painting on the lowered block");
		Painting painting = helper.findOneEntity(EntityTypes.PAINTING);
		helper.assertTrue(painting.survives(), "The painting would drop");
		helper.assertTrue(Math.abs(painting.getY() - middle) < 1.0E-3, "The painting is at " + painting.getY() + " instead of " + middle);
		helper.succeed();
	}

	@GameTest
	public void leashesAndSleepersUseTheRealHeight(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper);
		Put(space, Items.OAK_FENCE, SUPPORT, Direction.UP);
		LeashFenceKnotEntity knot = LeashFenceKnotEntity.getOrCreateKnot(helper.getLevel(), helper.absolutePos(TOP));
		helper.assertValueEqual(knot.getY(), helper.absolutePos(TOP).getY() + 0.375 - HALF, "height of the knot");
		knot.discard();
		helper.setBlock(TOP, Blocks.AIR);
		helper.setBlock(SUPPORT.south(), Blocks.STONE_SLAB);
		space.Player().setYRot(0.0F);
		Put(space, Items.BED.pick(DyeColor.RED), SUPPORT, Direction.UP);
		space.AssertHeight(TOP, -8);
		space.AssertHeight(TOP.south(), -8);
		Villager villager = helper.spawn(EntityTypes.VILLAGER, TOP.above());
		villager.startSleeping(helper.absolutePos(TOP));
		helper.assertTrue(villager.getY() < helper.absolutePos(TOP).getY() + 0.3, "The villager floats at " + villager.getY());
		helper.succeed();
	}

	@GameTest(maxTicks = 40)
	public void anArrowSticksInTheLowerHalf(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper);
		Put(space, Items.STONE, SUPPORT, Direction.UP);
		Vec3 start = Vec3.atLowerCornerOf(helper.absolutePos(TOP)).add(0.5, -0.2, 3.0);
		Arrow arrow = new Arrow(helper.getLevel(), start.x, start.y, start.z, new ItemStack(Items.ARROW), null);
		arrow.setDeltaMovement(0.0, 0.0, -2.0);
		helper.getLevel().addFreshEntity(arrow);
		helper.runAfterDelay(20, () -> {
			double distance = arrow.getZ() - helper.absolutePos(TOP).getZ();
			helper.assertTrue(arrow.isAlive() && Math.abs(distance - 1.0) < 0.2 && arrow.getY() > start.y - 0.2, "The arrow is at " + arrow.position());
			helper.succeed();
		});
	}

	@GameTest
	public void aHangingBlockFallsWithItsLoweredBlock(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper);
		Put(space, Items.STONE, SUPPORT, Direction.UP);
		helper.setBlock(SUPPORT, Blocks.AIR);
		space.Hold(Items.LANTERN, 1);
		helper.assertTrue(space.ClickAt(TOP, Direction.DOWN, new Vec3(0.5, -0.5, 0.5)).consumesAction(), "No lantern below the lowered block");
		helper.assertBlockPresent(Blocks.LANTERN, SUPPORT);
		helper.setBlock(TOP, Blocks.AIR);
		helper.assertBlockPresent(Blocks.AIR, SUPPORT);
		space.AssertDropped(1);
		helper.succeed();
	}

	@GameTest(maxTicks = 200, padding = 16)
	public void lightReachesTheOpenHalf(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper);
		Put(space, Items.STONE, SUPPORT, Direction.UP);
		helper.setBlock(TOP.east(3), Blocks.GLOWSTONE);
		helper.succeedWhen(() -> helper.assertTrue(Light(helper, TOP) >= 11, "The open half is dark: " + Light(helper, TOP)));
	}

	@GameTest(maxTicks = 200, padding = 16)
	public void loweredLampsShine(GameTestHelper helper) {
		SharedSpace space = OnSlab(helper);
		Put(space, Items.GLOWSTONE, SUPPORT, Direction.UP);
		helper.succeedWhen(() -> helper.assertTrue(Light(helper, TOP.above(2)) >= 12, "The lamp is too dark: " + Light(helper, TOP.above(2))));
	}

	private static int Light(GameTestHelper helper, BlockPos pos) {
		return helper.getLevel().getBrightness(LightLayer.BLOCK, helper.absolutePos(pos));
	}

	private static SharedSpace OnSlab(GameTestHelper helper) {
		helper.setBlock(SUPPORT, Blocks.STONE_SLAB);
		return new SharedSpace(helper);
	}

	/** Clicks the middle of the face where the block really is. */
	private static void Put(SharedSpace space, Item item, BlockPos pos, Direction face) {
		space.PutOn(item, pos, face);
	}

	private static void LookDown(GameTestHelper helper, SharedSpace space) {
		space.Player().snapTo(Vec3.atBottomCenterOf(helper.absolutePos(TOP.above())), 0.0F, 90.0F);
	}
}
