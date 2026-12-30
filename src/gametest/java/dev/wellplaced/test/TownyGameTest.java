package dev.wellplaced.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;

/** Checks that parts are protected like normal blocks. Without Towny, there is nothing to test. */
public final class TownyGameTest {
	/** Everything is in one column, because a town may end next to it. */
	private static final BlockPos FLOOR = new BlockPos(3, 1, 3);
	private static final BlockPos SPACE = FLOOR.above();
	private static final BlockPos SLAB = FLOOR.above(4);
	/** The players must not be in the way. */
	private static final BlockPos STANDS = FLOOR.above(10);

	@GameTest(maxTicks = 200)
	public void strangersCannotChangeParts(GameTestHelper helper) {
		if (!TestPlayers.HAS_TOWNY) {
			helper.succeed();
			return;
		}

		helper.setBlock(FLOOR, Blocks.STONE);
		ServerPlayer mayor = TestPlayers.Join(helper, STANDS);
		SharedSpace owner = new SharedSpace(helper, mayor);
		SharedSpace stranger = new SharedSpace(helper, TestPlayers.Join(helper, STANDS));
		helper.startSequence()
			.thenIdle(20)
			.thenExecute(() -> mayor.connection.handleChatCommand(new ServerboundChatCommandPacket("town new " + TestPlayers.UniqueName("T"))))
			.thenIdle(40)
			.thenExecute(() -> {
				owner.MustPut(Items.CANDLE, FLOOR, Direction.UP, 0.25, 0.25);
				owner.MustPut(Items.LEVER, FLOOR, Direction.UP, 0.5, 0.75);
				owner.AssertCount(SPACE, 2, "blocks of the owner");

				AssertRefused(helper, stranger, Items.SOUL_TORCH, FLOOR, 0.75, 0.25);
				AssertRefused(helper, stranger, Items.CANDLE, FLOOR, 0.75, 0.25);
				owner.AssertCount(SPACE, 2, "blocks after placing");
				stranger.Mine(FLOOR, Blocks.STONE);
				helper.assertTrue(owner.Main(FLOOR).is(Blocks.STONE), "A stranger mined a normal block");
				for (Block block : new Block[] {Blocks.CANDLE, Blocks.LEVER}) {
					stranger.Mine(SPACE, block);
					helper.assertTrue(owner.Items(SPACE).stream().anyMatch(item -> item.state().is(block)), "A stranger mined " + block);
					stranger.Use(SPACE, block);
				}

				owner.AssertCount(SPACE, 2, "blocks after mining");
				helper.assertTrue(owner.IsPart(SPACE, Blocks.LEVER), "The lever is no part");
				helper.assertFalse(owner.State(SPACE, Blocks.LEVER).getValue(LeverBlock.POWERED), "A stranger used the lever");
				owner.Use(SPACE, Blocks.LEVER);
				helper.assertTrue(owner.State(SPACE, Blocks.LEVER).getValue(LeverBlock.POWERED), "The owner cannot use the lever");

				owner.MustPut(Items.SOUL_TORCH, FLOOR, Direction.UP, 0.75, 0.25);

				helper.setBlock(SLAB, Blocks.STONE_SLAB);
				AssertRefused(helper, stranger, Items.OAK_SLAB, SLAB, 0.5, 0.5);
				AssertRefused(helper, stranger, Items.STONE, SLAB, 0.5, 0.5);
				helper.assertTrue(owner.Cell(SLAB).IsEmpty() && owner.Main(SLAB.above()).isAir(), "A stranger built on the slab");
				owner.PutOn(Items.OAK_SLAB, SLAB, Direction.UP);
			})
			.thenExecute(() -> {
				helper.getLevel().getServer().getPlayerList().remove(mayor);
				helper.getLevel().getServer().getPlayerList().remove(stranger.Player());
			})
			.thenSucceed();
	}

	/** Nothing happens, and the player keeps the item. */
	private static void AssertRefused(GameTestHelper helper, SharedSpace player, Item item, BlockPos pos, double u, double v) {
		boolean isUsed = player.Put(item, pos, Direction.UP, u, v).consumesAction();
		helper.assertFalse(isUsed, "A stranger placed " + item);
		helper.assertTrue(player.Player().getMainHandItem().is(item), "The stranger lost " + item);
	}
}
