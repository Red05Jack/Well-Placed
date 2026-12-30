package dev.wellplaced.test;

import dev.wellplaced.part.Part;
import dev.wellplaced.part.PartCell;
import dev.wellplaced.part.PartFocus;
import dev.wellplaced.part.PartSlots;
import dev.wellplaced.part.PartStorage;
import dev.wellplaced.part.SmallBlocks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.Vec3;

/** Clicks and looks at block spaces that several small blocks share. All positions are relative to the test. */
final class SharedSpace {
	private final GameTestHelper m_helper;
	private final ServerPlayer m_player;

	SharedSpace(GameTestHelper helper) {
		this(helper, TestPlayers.Create(helper));
		this.m_player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 7))));
		this.m_player.setOnGround(true);
	}

	/** Lets this player click. */
	SharedSpace(GameTestHelper helper, ServerPlayer player) {
		this.m_helper = helper;
		this.m_player = player;
	}

	ServerPlayer Player() {
		return this.m_player;
	}

	ServerLevel Level() {
		return this.m_helper.getLevel();
	}

	/** Removes everything from a block space without drops. */
	void Clear(BlockPos pos) {
		PartStorage.SetCell(this.Level(), this.m_helper.absolutePos(pos), PartCell.EMPTY);
		this.m_helper.setBlock(pos, Blocks.AIR);
	}

	ItemStack Hold(Item item, int count) {
		this.m_player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, count));
		return this.m_player.getMainHandItem();
	}

	/** Clicks a face of a block. The two numbers are the location on the face, along x or z first and along z or y second. */
	InteractionResult Click(BlockPos pos, Direction face, double u, double v) {
		Vec3 location = switch (face.getAxis()) {
			case X -> new Vec3(face == Direction.EAST ? 1.0 : 0.0, v, u);
			case Y -> new Vec3(u, face == Direction.UP ? 1.0 : 0.0, v);
			case Z -> new Vec3(u, v, face == Direction.SOUTH ? 1.0 : 0.0);
		};
		return this.ClickAt(pos, face, location);
	}

	InteractionResult ClickAt(BlockPos pos, Direction face, Vec3 location) {
		BlockPos absolute = this.m_helper.absolutePos(pos);
		BlockHitResult hit = new BlockHitResult(location.add(Vec3.atLowerCornerOf(absolute)), face, absolute, false);
		return this.m_player.gameMode.useItemOn(this.m_player, this.Level(), this.m_player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
	}

	InteractionResult Put(Item item, BlockPos pos, Direction face, double u, double v) {
		this.Hold(item, 1);
		return this.Click(pos, face, u, v);
	}

	void MustPut(Item item, BlockPos pos, Direction face, double u, double v) {
		this.m_helper.assertTrue(this.Put(item, pos, face, u, v).consumesAction(), item + " was not placed");
	}

	/** Clicks the middle of the face where the main block really is. */
	void PutOn(Item item, BlockPos pos, Direction face) {
		this.Hold(item, 1);
		BlockPos absolute = this.m_helper.absolutePos(pos);
		AABB box = this.Main(pos).getShape(this.Level(), absolute).bounds();
		Vec3 half = new Vec3(box.getXsize() / 2.0, box.getYsize() / 2.0, box.getZsize() / 2.0);
		InteractionResult result = this.ClickAt(pos, face, box.getCenter().add(face.getUnitVec3().multiply(half)));
		this.m_helper.assertTrue(result.consumesAction(), item + " was not placed");
	}

	/** Clicks the side of the fence that is the main block. The number is the location along the side. */
	void ClickRow(Item item, BlockPos pos, Direction side, double along) {
		this.Hold(item, 1);
		VoxelShape shape = this.Main(pos).getShape(this.Level(), this.m_helper.absolutePos(pos));
		boolean isAlongX = side.getAxis() == Direction.Axis.Z;
		double height = 0.75;
		double surface = shape.toAabbs().stream()
			.filter(box -> box.minY <= height && box.maxY >= height)
			.filter(box -> along >= (isAlongX ? box.minX : box.minZ) && along <= (isAlongX ? box.maxX : box.maxZ))
			.mapToDouble(box -> side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? box.max(side.getAxis()) : -box.min(side.getAxis()))
			.max().orElseThrow(() -> this.m_helper.assertionException("Nothing to click at " + this.Main(pos)));
		double location = Math.abs(surface);
		Vec3 point = isAlongX ? new Vec3(along, height, location) : new Vec3(location, height, along);
		this.m_helper.assertTrue(this.ClickAt(pos, side, point).consumesAction(), item + " was not placed");
	}

	void AssertHeight(BlockPos pos, int expected) {
		this.m_helper.assertValueEqual(this.Cell(pos).MainShift().getY(), expected, "height of " + this.Main(pos));
	}

	/** Clicks the middle of a face of the block. */
	InteractionResult ClickItem(BlockPos pos, Block block, Direction face) {
		Vec3 center = this.Find(pos, block).Bounds().getCenter();
		Vec3 half = new Vec3(
			this.Find(pos, block).Bounds().getXsize() / 2.0, this.Find(pos, block).Bounds().getYsize() / 2.0, this.Find(pos, block).Bounds().getZsize() / 2.0
		);
		return this.ClickAt(pos, face, center.add(face.getUnitVec3().multiply(half)));
	}

	/** Uses the empty hand on the block. */
	InteractionResult Use(BlockPos pos, Block block) {
		this.m_player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		return this.ClickItem(pos, block, Direction.UP);
	}

	BlockState Main(BlockPos pos) {
		return this.m_helper.getBlockState(pos);
	}

	PartCell Cell(BlockPos pos) {
		return PartStorage.Cell(this.Level(), this.m_helper.absolutePos(pos));
	}

	/** The main block, if it is small, and all parts. */
	List<Part> Items(BlockPos pos) {
		List<Part> items = new ArrayList<>();
		if (SmallBlocks.Slots(this.Main(pos)) > 0) {
			items.add(new Part(1, Direction.DOWN, this.Cell(pos).MainShift(), this.Main(pos)));
		}

		items.addAll(this.Cell(pos).Parts());
		return items;
	}

	Part Find(BlockPos pos, Block block) {
		return this.Items(pos).stream().filter(item -> item.state().is(block)).findFirst()
			.orElseThrow(() -> this.m_helper.assertionException("Missing " + block + " in " + this.Items(pos)));
	}

	BlockState State(BlockPos pos, Block block) {
		return this.Find(pos, block).state();
	}

	boolean IsPart(BlockPos pos, Block block) {
		return this.Cell(pos).Parts().stream().anyMatch(part -> part.state().is(block));
	}

	void AssertCount(BlockPos pos, int expected, String name) {
		this.m_helper.assertValueEqual(this.Items(pos).size(), expected, name);
	}

	/** Mines the main block or the part at once. */
	void Mine(BlockPos pos, Block block) {
		// Some blocks only drop when they are mined with a pickaxe.
		this.Hold(Items.NETHERITE_PICKAXE, 1);
		BlockPos absolute = this.m_helper.absolutePos(pos);
		int slot = this.IsPart(pos, block)
			? this.Cell(pos).Parts().stream().filter(part -> part.state().is(block)).findFirst().orElseThrow().Slot()
			: PartSlots.NONE;
		PartFocus.Run(this.Level(), absolute, slot, () -> this.m_player.gameMode.destroyBlock(absolute));
	}

	int Dropped() {
		return this.m_helper.getEntities(EntityTypes.ITEM).stream().mapToInt(entity -> entity.getItem().getCount()).sum();
	}

	void AssertDropped(int expected) {
		List<ItemStack> items = this.m_helper.getEntities(EntityTypes.ITEM).stream().map(ItemEntity::getItem).toList();
		this.m_helper.assertValueEqual(this.Dropped(), expected, "dropped items " + items);
	}
}
