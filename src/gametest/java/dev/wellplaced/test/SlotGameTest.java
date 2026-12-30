package dev.wellplaced.test;

import dev.wellplaced.part.Part;
import dev.wellplaced.part.PartArranger;
import dev.wellplaced.part.PartCell;
import dev.wellplaced.part.PlaceTarget;
import dev.wellplaced.part.SmallBlocks;
import dev.wellplaced.part.Surface;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Covers how many parts fit on every support and where they stand. */
public class SlotGameTest {
	private static final BlockPos POS = new BlockPos(12, 34, 56);
	private static final Vec3 CENTER = new Vec3(0.5, 0.5, 0.5);
	private static final Surface FLOOR = new Surface(Direction.DOWN, 0);
	private static final Surface STEP = new Surface(Direction.DOWN, 1);
	private static final BlockState CANDLE = Blocks.CANDLE.defaultBlockState();
	private static final BlockState STAIR = Blocks.OAK_STAIRS.defaultBlockState();
	private static final VoxelShape FULL = Shapes.block();
	private static final VoxelShape AIR = Shapes.empty();

	@GameTest
	public void fullBlockCarriesFourOnEverySide(GameTestHelper helper) {
		for (Direction support : Direction.values()) {
			AssertCapacity(helper, "full block " + support, ButtonOn(support), new Surface(support, 0), AIR, FULL, 4);
		}

		AssertCapacity(helper, "nothing", CANDLE, FLOOR, AIR, AIR, 0);
		helper.succeed();
	}

	@GameTest
	public void slabsCarryFourOnTheOpenSide(GameTestHelper helper) {
		BlockState slab = Blocks.OAK_SLAB.defaultBlockState();
		VoxelShape bottom = Shape(slab);
		VoxelShape top = Shape(slab.setValue(SlabBlock.TYPE, SlabType.TOP));
		AssertCapacity(helper, "on a bottom slab", CANDLE, STEP, bottom, AIR, 4);
		AssertCapacity(helper, "on a top slab", CANDLE, FLOOR, AIR, top, 4);
		AssertCapacity(helper, "below a top slab", ButtonOn(Direction.UP), new Surface(Direction.UP, 1), top, AIR, 4);
		AssertCapacity(helper, "below a bottom slab", ButtonOn(Direction.UP), new Surface(Direction.UP, 0), AIR, bottom, 4);
		helper.succeed();
	}

	@GameTest
	public void stairsCarryPartsOnBothSteps(GameTestHelper helper) {
		Map<StairsShape, Integer> lowerSteps = Map.of(
			StairsShape.STRAIGHT, 2, StairsShape.OUTER_LEFT, 3, StairsShape.OUTER_RIGHT, 3, StairsShape.INNER_LEFT, 1, StairsShape.INNER_RIGHT, 1
		);
		for (Direction facing : Direction.Plane.HORIZONTAL) {
			lowerSteps.forEach((shape, lower) -> {
				BlockState stair = STAIR.setValue(StairBlock.FACING, facing).setValue(StairBlock.SHAPE, shape);
				VoxelShape upright = Shape(stair);
				VoxelShape flipped = Shape(stair.setValue(StairBlock.HALF, Half.TOP));
				String name = facing + " " + shape;
				AssertCapacity(helper, name + " lower step", CANDLE, STEP, upright, AIR, lower);
				AssertCapacity(helper, name + " upper step", CANDLE, FLOOR, AIR, upright, 4 - lower);
				AssertCapacity(helper, name + " flipped, middle", ButtonOn(Direction.UP), new Surface(Direction.UP, 1), flipped, AIR, lower);
				AssertCapacity(helper, name + " flipped, bottom", ButtonOn(Direction.UP), new Surface(Direction.UP, 0), AIR, flipped, 4 - lower);
			});
		}

		helper.succeed();
	}

	@GameTest
	public void verticalHalfLeavesTwoSlots(GameTestHelper helper) {
		VoxelShape half = Shapes.box(0.0, 0.0, 0.5, 1.0, 1.0, 1.0);
		AssertCapacity(helper, "next to it", CANDLE, FLOOR, half, FULL, 2);
		AssertCapacity(helper, "on its upper edge", CANDLE, FLOOR, AIR, half, 2);
		AssertCapacity(helper, "on its open side", ButtonOn(Direction.SOUTH), new Surface(Direction.SOUTH, 1), half, AIR, 4);
		helper.succeed();
	}

	@GameTest
	public void wideBlocksNeedTwoSlots(GameTestHelper helper) {
		BlockState wallTorch = Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.SOUTH);
		BlockState lever = Blocks.LEVER.defaultBlockState();
		Surface wall = new Surface(Direction.NORTH, 0);
		AssertCapacity(helper, "wall torch", wallTorch, wall, AIR, FULL, 2);
		AssertCapacity(helper, "wall lever", lever.setValue(LeverBlock.FACING, Direction.SOUTH), wall, AIR, FULL, 2);
		AssertCapacity(helper, "floor lever", lever.setValue(LeverBlock.FACE, AttachFace.FLOOR), FLOOR, AIR, FULL, 2);
		AssertCapacity(helper, "standing torch", Blocks.TORCH.defaultBlockState(), FLOOR, AIR, FULL, 4);
		AssertCapacity(helper, "fence", Blocks.OAK_FENCE.defaultBlockState(), FLOOR, AIR, FULL, 2);

		PartCell cell = Add(PartCell.EMPTY, Blocks.OAK_FENCE.defaultBlockState(), FLOOR, AIR, FULL, CENTER).cell();
		AssertCapacity(helper, "next to a fence", cell, CANDLE, FLOOR, AIR, FULL, 2);
		helper.succeed();
	}

	@GameTest
	public void stepIsFullWithACandleAndAWallButton(GameTestHelper helper) {
		VoxelShape stair = Shape(STAIR);
		Surface riser = new Surface(Direction.NORTH, 1);
		BlockState button = ButtonOn(Direction.NORTH);
		PartCell candleFirst = Add(PartCell.EMPTY, CANDLE, STEP, stair, AIR, new Vec3(0.25, 0.5, 0.75)).cell();
		PartArranger.Result both = Add(candleFirst, button, riser, stair, AIR, new Vec3(0.75, 0.75, 0.5));
		helper.assertTrue(both != null, "The button does not fit next to the candle");
		AssertNoClash(helper, "candle and button", both.cell());
		AssertCapacity(helper, "third candle", both.cell(), CANDLE, STEP, stair, AIR, 0);
		AssertCapacity(helper, "third button", both.cell(), button, riser, stair, AIR, 0);

		PartCell buttonFirst = Add(PartCell.EMPTY, button, riser, stair, AIR, new Vec3(0.75, 0.75, 0.5)).cell();
		AssertCapacity(helper, "candle after button", buttonFirst, CANDLE, STEP, stair, AIR, 1);
		helper.succeed();
	}

	@GameTest
	public void tallBlocksReserveTheSlotAbove(GameTestHelper helper) {
		BlockState lantern = Blocks.LANTERN.defaultBlockState();
		Surface ceiling = new Surface(Direction.UP, 0);
		PartCell lanterns = Fill(PartCell.EMPTY, lantern, FLOOR, AIR, FULL);
		AssertCapacity(helper, "buttons above lanterns", lanterns, ButtonOn(Direction.UP), ceiling, AIR, FULL, 0);
		PartCell candles = Fill(PartCell.EMPTY, CANDLE, FLOOR, AIR, FULL);
		AssertCapacity(helper, "buttons above candles", candles, ButtonOn(Direction.UP), ceiling, AIR, FULL, 4);
		AssertCapacity(helper, "hanging lanterns above candles", candles, lantern.setValue(LanternBlock.HANGING, true), ceiling, AIR, FULL, 0);
		helper.succeed();
	}

	@GameTest
	public void theShapeDecidesWhatIsSmall(GameTestHelper helper) {
		List<Block> small = List.of(
			Blocks.CANDLE, Blocks.FLOWER_POT, Blocks.POPPY, Blocks.SHORT_GRASS, Blocks.OAK_SAPLING, Blocks.LANTERN, Blocks.IRON_CHAIN, Blocks.STONE_BUTTON,
			Blocks.TORCH, Blocks.REDSTONE_TORCH, Blocks.END_ROD, Blocks.SEA_PICKLE
		);
		List<Block> wide = List.of(
			Blocks.LEVER, Blocks.WALL_TORCH, Blocks.REDSTONE_WALL_TORCH, Blocks.OAK_FENCE, Blocks.COBBLESTONE_WALL, Blocks.GLASS_PANE, Blocks.IRON_BARS,
			Blocks.OAK_FENCE_GATE
		);
		List<Block> normal = List.of(
			Blocks.AIR, Blocks.STONE, Blocks.OAK_SLAB, Blocks.OAK_STAIRS, Blocks.OAK_SIGN, Blocks.SKELETON_SKULL, Blocks.CHEST, Blocks.OAK_DOOR,
			Blocks.ROSE_BUSH, Blocks.WHEAT, Blocks.RAIL, Blocks.REDSTONE_WIRE, Blocks.STONE_PRESSURE_PLATE, Blocks.WATER, Blocks.SNOW, Blocks.CAKE
		);
		small.forEach(block -> helper.assertValueEqual(SmallBlocks.Slots(block.defaultBlockState()), 1, "slots of " + block));
		wide.forEach(block -> helper.assertValueEqual(SmallBlocks.Slots(block.defaultBlockState()), 2, "slots of " + block));
		normal.forEach(block -> helper.assertValueEqual(SmallBlocks.Slots(block.defaultBlockState()), 0, "slots of " + block));
		helper.succeed();
	}

	@GameTest
	public void oneStandsInTheMiddle(GameTestHelper helper) {
		Vec3 corner = new Vec3(0.1, 0.0, 0.9);
		helper.assertValueEqual(Add(PartCell.EMPTY, CANDLE, FLOOR, AIR, FULL, corner).added().Offset(), Vec3.ZERO, "offset on a full block");
		Part onStep = Add(PartCell.EMPTY, CANDLE, STEP, Shape(STAIR), AIR, corner).added();
		helper.assertValueEqual(onStep.Offset(), new Vec3(0.0, 0.5, 0.25), "offset on a step");
		helper.succeed();
	}

	@GameTest
	public void groupsAreSpreadLikeSeaPickles(GameTestHelper helper) {
		List<BlockState> states = List.of(CANDLE, Blocks.FLOWER_POT.defaultBlockState(), Blocks.LANTERN.defaultBlockState());
		for (BlockState state : states) {
			for (int seed = 0; seed < 50; seed++) {
				PartCell cell = PartCell.EMPTY;
				for (int count = 1; count <= 4; count++) {
					Vec3 click = new Vec3(count % 2 == 0 ? 0.2 : 0.8, 0.0, seed % 3 * 0.4 + 0.1);
					PartArranger.Result result = PartArranger.Add(cell, state, PlaceTarget.Of(POS.east(seed), FLOOR, click, AIR, FULL));
					helper.assertTrue(result != null, "No place for number " + count);
					cell = result.cell();
					helper.assertValueEqual(cell.Parts().size(), count, "parts");
					AssertNoClash(helper, count + " of " + state, cell);
					if (count == 2) {
						AABB first = cell.Parts().get(0).Bounds();
						AABB second = cell.Parts().get(1).Bounds();
						helper.assertTrue(
							Math.abs(first.getCenter().x - second.getCenter().x) > 0.2 && Math.abs(first.getCenter().z - second.getCenter().z) > 0.2,
							"Two blocks are not staggered"
						);
					}
				}
			}
		}

		helper.succeed();
	}

	@GameTest(maxTicks = 100)
	public void mixedPartsOnFloorWallAndCeilingNeverOverlap(GameTestHelper helper) {
		RandomSource random = RandomSource.create(7L);
		List<Surface> surfaces = List.of(FLOOR, new Surface(Direction.NORTH, 0), new Surface(Direction.UP, 0));
		List<BlockState> standing = List.of(CANDLE, Blocks.FLOWER_POT.defaultBlockState(), Blocks.TORCH.defaultBlockState(), Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 4));
		for (int run = 0; run < 400; run++) {
			PartCell cell = PartCell.EMPTY;
			for (int step = 0; step < 12; step++) {
				if (!cell.Parts().isEmpty() && random.nextInt(4) == 0) {
					cell = cell.WithState(cell.Parts().get(random.nextInt(cell.Parts().size())).Slot(), Blocks.AIR.defaultBlockState());
					continue;
				}

				Surface surface = surfaces.get(random.nextInt(surfaces.size()));
				BlockState state = surface.equals(FLOOR) ? standing.get(random.nextInt(standing.size())) : ButtonOn(surface.support());
				Vec3 click = new Vec3(random.nextDouble(), random.nextDouble(), random.nextDouble());
				PartArranger.Result result = PartArranger.Add(cell, state, PlaceTarget.Of(POS.east(run), surface, click, AIR, FULL));
				cell = result == null ? cell : result.cell();
				AssertNoClash(helper, "run " + run + ", step " + step + ": " + cell.Parts(), cell);
			}
		}

		helper.succeed();
	}

	@GameTest
	public void theClickDecidesTheDirection(GameTestHelper helper) {
		for (int quadrant = 0; quadrant < 4; quadrant++) {
			double x = (quadrant & 1) == 0 ? 0.25 : 0.75;
			double z = (quadrant & 2) == 0 ? 0.25 : 0.75;
			PartCell cell = Add(PartCell.EMPTY, CANDLE, FLOOR, AIR, FULL, CENTER).cell();
			for (int count = 2; count <= 4; count++) {
				PartArranger.Result result = Add(cell, Blocks.TORCH.defaultBlockState(), FLOOR, AIR, FULL, new Vec3(x, 0.0, z));
				Vec3 center = result.added().Bounds().getCenter();
				String name = "quadrant " + quadrant + ", block " + count;
				helper.assertTrue(result.added().Slot() == new Surface(Direction.DOWN, 0).Octant(quadrant, 0), "Wrong slot: " + name);
				helper.assertTrue((center.x - 0.5) * (x - 0.5) >= 0.0 && (center.z - 0.5) * (z - 0.5) >= 0.0, "Wrong direction: " + name + " " + center);
				cell = result.cell();
			}
		}

		helper.succeed();
	}

	@GameTest
	public void thePositionDecidesTheIrregularities(GameTestHelper helper) {
		PartCell cell = Fill(PartCell.EMPTY, CANDLE, FLOOR, AIR, FULL);
		helper.assertValueEqual(Fill(PartCell.EMPTY, CANDLE, FLOOR, AIR, FULL), cell, "same position");
		boolean isVaried = false;
		for (int distance = 1; distance < 5; distance++) {
			PartCell other = PartCell.EMPTY;
			for (int count = 0; count < 4; count++) {
				other = PartArranger.Add(other, CANDLE, PlaceTarget.Of(POS.east(distance), FLOOR, CENTER, AIR, FULL)).cell();
			}

			isVaried |= !other.equals(cell);
		}

		helper.assertTrue(isVaried, "All positions look the same");
		helper.succeed();
	}

	@GameTest
	public void removingAPartLeavesTheOthersInPlace(GameTestHelper helper) {
		PartCell cell = Fill(PartCell.EMPTY, CANDLE, FLOOR, AIR, FULL);
		List<Part> expected = new ArrayList<>(cell.Parts());
		Part removed = expected.remove(1);
		helper.assertValueEqual(cell.WithState(removed.Slot(), Blocks.AIR.defaultBlockState()).Parts(), expected, "remaining parts");
		helper.succeed();
	}

	@GameTest
	public void hitFacesLeadToTheRightSurface(GameTestHelper helper) {
		helper.assertValueEqual(Surface.At(Direction.UP, new Vec3(0.5, 0.501, 0.8)), STEP, "top of a step");
		helper.assertValueEqual(Surface.At(Direction.UP, new Vec3(0.5, 0.001, 0.8)), FLOOR, "top of a full block");
		helper.assertValueEqual(Surface.At(Direction.SOUTH, new Vec3(0.5, 0.7, 0.501)), new Surface(Direction.NORTH, 1), "riser of a stair");
		helper.assertValueEqual(Surface.At(Direction.DOWN, new Vec3(0.5, 0.499, 0.8)), new Surface(Direction.UP, 1), "below a top slab");
		helper.assertValueEqual(Surface.At(Direction.WEST, new Vec3(0.999, 0.7, 0.5)), new Surface(Direction.EAST, 0), "side of a full block");
		helper.succeed();
	}

	private static void AssertCapacity(
		GameTestHelper helper, String name, BlockState state, Surface surface, VoxelShape main, VoxelShape behind, int expected
	) {
		AssertCapacity(helper, name, PartCell.EMPTY, state, surface, main, behind, expected);
	}

	private static void AssertCapacity(
		GameTestHelper helper, String name, PartCell cell, BlockState state, Surface surface, VoxelShape main, VoxelShape behind, int expected
	) {
		PartCell full = Fill(cell, state, surface, main, behind);
		helper.assertValueEqual(full.Parts().size() - cell.Parts().size(), expected, "capacity: " + name);
		int reserved = 0;
		for (Part part : full.Parts()) {
			helper.assertTrue((reserved & part.octants()) == 0, "Two parts share an octant: " + name);
			reserved |= part.octants();
		}
	}

	private static PartCell Fill(PartCell cell, BlockState state, Surface surface, VoxelShape main, VoxelShape behind) {
		PartArranger.Result result = Add(cell, state, surface, main, behind, CENTER);
		while (result != null) {
			cell = result.cell();
			result = Add(cell, state, surface, main, behind, CENTER);
		}

		return cell;
	}

	private static PartArranger.Result Add(PartCell cell, BlockState state, Surface surface, VoxelShape main, VoxelShape behind, Vec3 click) {
		return PartArranger.Add(cell, state, PlaceTarget.Of(POS, surface, click, main, behind));
	}

	private static void AssertNoClash(GameTestHelper helper, String name, PartCell cell) {
		AABB space = new AABB(BlockPos.ZERO).inflate(1.0E-6);
		for (Part part : cell.Parts()) {
			AABB bounds = part.Bounds();
			helper.assertTrue(space.contains(bounds.getMinPosition()) && space.contains(bounds.getMaxPosition()), "Outside of the block space: " + name);
			for (Part other : cell.Parts()) {
				helper.assertTrue(part == other || !bounds.deflate(1.0E-6).intersects(other.Bounds()), "Two hitboxes overlap: " + name);
			}
		}
	}

	private static BlockState ButtonOn(Direction support) {
		BlockState button = Blocks.STONE_BUTTON.defaultBlockState();
		return switch (support) {
			case DOWN -> button.setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR);
			case UP -> button.setValue(BlockStateProperties.ATTACH_FACE, AttachFace.CEILING);
			default -> button.setValue(BlockStateProperties.ATTACH_FACE, AttachFace.WALL)
				.setValue(BlockStateProperties.HORIZONTAL_FACING, support.getOpposite());
		};
	}

	private static VoxelShape Shape(BlockState state) {
		return state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
	}
}
