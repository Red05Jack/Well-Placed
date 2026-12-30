package dev.wellplaced.test;

import dev.wellplaced.part.PartCell;
import dev.wellplaced.part.PartStorage;
import dev.wellplaced.rules.Feature;
import dev.wellplaced.slab.VerticalMode;
import dev.wellplaced.slab.VerticalSlabBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;

/** Tries out every function once, always at the same place. */
final class SwitchScene {
	private static final BlockPos FLOOR = new BlockPos(3, 1, 3);
	private static final BlockPos POS = FLOOR.above();

	private final GameTestHelper m_helper;
	private final SharedSpace m_space;

	SwitchScene(GameTestHelper helper) {
		this.m_helper = helper;
		this.m_space = new SharedSpace(helper);
	}

	ServerPlayer Player() {
		return this.m_space.Player();
	}

	/** Uses the function in a cleared place and returns whether it did something. */
	boolean IsActive(Feature feature) {
		this.Clear();
		return switch (feature) {
			case SMALL_BLOCKS -> this.Shares(Blocks.STONE);
			case STAIR_SEATING -> {
				this.m_helper.setBlock(FLOOR, Blocks.OAK_STAIRS);
				this.m_space.Hold(Items.CANDLE, 1);
				yield this.m_space.ClickAt(FLOOR, Direction.UP, new Vec3(0.5, 0.5, 0.75)).consumesAction() && !this.m_space.Cell(FLOOR).IsEmpty();
			}
			case SLAB_SEATING -> this.Sits(Items.LANTERN);
			case SLAB_STACKING -> this.Sits(Items.STONE);
			case FENCE_ROWS -> {
				BlockPos.betweenClosed(POS.west(), POS.east()).forEach(pos -> this.m_helper.setBlock(pos, Blocks.OAK_FENCE));
				this.m_space.Hold(Items.OAK_FENCE, 1);
				this.m_space.ClickAt(POS, Direction.SOUTH, new Vec3(0.2, 0.8, 0.56));
				yield !this.m_space.Cell(POS).Parts().isEmpty();
			}
			case MIXED_SLABS -> {
				this.m_helper.setBlock(POS, Blocks.OAK_SLAB);
				this.m_space.Hold(Items.STONE_SLAB, 1);
				this.m_space.ClickAt(POS, Direction.UP, new Vec3(0.5, 0.5, 0.5));
				yield !this.m_space.Cell(POS).Parts().isEmpty();
			}
			case VERTICAL_SLABS -> {
				VerticalMode.Set(this.Player(), true);
				this.m_space.Put(Items.STONE_SLAB, FLOOR, Direction.UP, 0.5, 0.1);
				VerticalMode.Set(this.Player(), false);
				yield this.m_space.Main(POS).getBlock() instanceof VerticalSlabBlock;
			}
			case HALF_STEP_REDSTONE -> this.Sits(Items.REDSTONE);
			case WATER_ABOVE_SLABS -> this.WaterStaysAbove();
		};
	}

	private void Clear() {
		BlockPos.betweenClosed(FLOOR.offset(-1, 0, -1), FLOOR.offset(1, 3, 1)).forEach(pos -> {
			PartStorage.SetCell(this.m_space.Level(), this.m_helper.absolutePos(pos), PartCell.EMPTY);
			this.m_helper.setBlock(pos, pos.getY() == FLOOR.getY() ? Blocks.STONE : Blocks.AIR);
		});
	}

	private boolean Shares(Block floor) {
		this.m_helper.setBlock(FLOOR, floor);
		this.m_space.Put(Items.TORCH, FLOOR, Direction.UP, 0.25, 0.25);
		this.m_space.Put(Items.TORCH, FLOOR, Direction.UP, 0.75, 0.75);
		return this.m_space.Items(POS).size() == 2;
	}

	/** Whether the item is placed on a slab without a gap. */
	private boolean Sits(Item item) {
		this.m_helper.setBlock(FLOOR, Blocks.STONE_SLAB);
		this.m_space.Hold(item, 1);
		boolean isPlaced = this.m_space.ClickAt(FLOOR, Direction.UP, new Vec3(0.5, 0.5, 0.5)).consumesAction();
		// A small block goes into the space of the slab.
		return isPlaced && (this.m_space.Cell(POS).MainShift().getY() < 0 || !this.m_space.Cell(FLOOR).Parts().isEmpty());
	}

	private boolean WaterStaysAbove() {
		this.m_helper.setBlock(FLOOR, Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
		this.Player().setPos(Vec3.atBottomCenterOf(this.m_helper.absolutePos(POS.above())));
		this.Player().setXRot(90.0F);
		this.m_space.Hold(Items.WATER_BUCKET, 1).use(this.m_space.Level(), this.Player(), InteractionHand.MAIN_HAND);
		return this.m_space.Main(POS).is(Blocks.WATER);
	}
}
