package dev.wellplaced.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.wellplaced.part.PartCell;
import dev.wellplaced.part.PartStorage;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Places blocks on slabs and stairs and takes screenshots. */
public class SlabClientTest implements FabricClientGameTest {
	private static final int FLOOR = -60;
	private static final int LENGTH = 9;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!ClientSteps.IsSelected(SlabClientTest.class)) {
			return;
		}

		context.getInput().resizeWindow(1280, 720);
		TestWorldSave save;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			save = world.getWorldSave();
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.runCommand("time set noon");
			server.runCommand("gamerule minecraft:advance_time false");
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamemode creative @a");
			server.runCommand("tp @a 3.5 -56 6.5 180 25");
			BuildRow(server);
			BuildDecoration(server);
			BuildRails(server);
			ClientSteps.View(context, server, connection, "slab-1-row", "3.5 -57 6.5 180 25");
			ClientSteps.View(context, server, connection, "slab-2-behind", "3.5 -58 -3.5 0 20");
			ClientSteps.View(context, server, connection, "slab-3-decoration", "3.5 -57.5 13.5 180 25");
			ClientSteps.View(context, server, connection, "slab-4-rails", "3.5 -57.5 21.5 180 25");
			PlaceByHand(context, server, connection);
			PlaceOnWall(context, server, connection);
			PushWithPiston(context, server, connection);
		}

		try (TestSingleplayerContext world = save.open()) {
			world.getConnection().waitForChunksRender();
			ClientSteps.View(context, world.getServer(), world.getConnection(), "slab-8-reloaded", "3.5 -57 6.5 180 25");
		}
	}

	/** Blocks of all kinds next to each other, with normal blocks at both ends. */
	private static void BuildRow(TestServerContext server) {
		server.runCommand("fill 0 -60 0 8 -60 0 smooth_stone_slab");
		server.runCommand("fill -1 -60 0 -1 -59 0 bricks");
		server.runCommand("fill 9 -60 0 9 -59 0 bricks");
		String[] items = {"stone", "grass_block", "glass", "glass", "chest", "oak_door", "oak_slab", "glowstone", "oak_stairs"};
		for (int x = 0; x < LENGTH; x++) {
			ClientSteps.PlaceOnServer(server, items[x], new BlockPos(x, FLOOR, 0), Direction.UP);
		}

		ClientSteps.PlaceOnServer(server, "poppy", new BlockPos(1, FLOOR + 1, 0), Direction.UP, -0.3, 0.3);
		ClientSteps.PlaceOnServer(server, "candle", new BlockPos(1, FLOOR + 1, 0), Direction.UP, 0.3, 0.3);
		ClientSteps.PlaceOnServer(server, "stone", new BlockPos(0, FLOOR + 1, 0), Direction.UP);
	}

	private static void BuildDecoration(TestServerContext server) {
		server.runCommand("fill 0 -60 8 8 -60 8 smooth_stone_slab");
		server.runCommand("setblock 7 -60 8 oak_stairs[facing=north]");
		server.runCommand("setblock 8 -60 8 oak_stairs[facing=east]");
		server.runCommand("fill 3 -58 8 4 -58 8 smooth_stone_slab[type=top]");
		for (double x : new double[] {-0.3, 0.3}) {
			ClientSteps.PlaceOnServer(server, "flower_pot", new BlockPos(0, FLOOR, 8), Direction.UP, x, 0.3);
			ClientSteps.PlaceOnServer(server, "candle", new BlockPos(0, FLOOR, 8), Direction.UP, x, -0.3);
		}

		ClientSteps.PlaceOnServer(server, "item_frame", new BlockPos(1, FLOOR, 8), Direction.UP);
		ClientSteps.PlaceOnServer(server, "oak_planks", new BlockPos(2, FLOOR, 8), Direction.UP);
		ClientSteps.PlaceOnServer(server, "painting", new BlockPos(2, FLOOR + 1, 8), Direction.SOUTH);
		ClientSteps.PlaceOnServer(server, "lantern", new BlockPos(3, FLOOR + 2, 8), Direction.DOWN);
		ClientSteps.PlaceOnServer(server, "stone", new BlockPos(4, FLOOR + 2, 8), Direction.DOWN);
		ClientSteps.PlaceOnServer(server, "snow", new BlockPos(5, FLOOR, 8), Direction.UP);
		ClientSteps.PlaceOnServer(server, "lantern", new BlockPos(6, FLOOR, 8), Direction.UP);
		ClientSteps.PlaceOnServer(server, "stone_button", new BlockPos(6, FLOOR, 8), Direction.SOUTH);
		ClientSteps.PlaceOnServer(server, "candle", new BlockPos(7, FLOOR, 8), new Vec3(0.2, 0.5, 0.8));
		ClientSteps.PlaceOnServer(server, "candle", new BlockPos(7, FLOOR, 8), new Vec3(0.8, 0.5, 0.8));
		ClientSteps.PlaceOnServer(server, "flower_pot", new BlockPos(8, FLOOR, 8), new Vec3(0.2, 0.5, 0.3));
	}

	private static void BuildRails(TestServerContext server) {
		server.runCommand("fill 2 -60 16 4 -60 16 smooth_stone_slab");
		server.runCommand("setblock 5 -60 16 stone");
		server.runCommand("setblock 6 -60 16 stone");
		for (int x = 2; x <= 6; x++) {
			ClientSteps.PlaceOnServer(server, "rail", new BlockPos(x, FLOOR, 16), Direction.UP);
		}

		ClientSteps.PlaceOnServer(server, "rail", new BlockPos(1, FLOOR - 1, 16), Direction.UP);
		ClientSteps.PlaceOnServer(server, "rail", new BlockPos(0, FLOOR - 1, 16), Direction.UP);
		server.runCommand("summon minecart 3.5 -59.4 16.5");
	}

	/** Real mouse clicks check that the client predicts the same place as the server. */
	private static void PlaceByHand(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		server.runCommand("setblock 0 -60 24 smooth_stone_slab");
		server.runCommand("tp @a 0.5 -60 26.6");
		BlockPos slab = new BlockPos(0, FLOOR, 24);
		ClientSteps.Give(context, server, connection, "stone");
		ClientSteps.Aim(context, new Vec3(0.5, FLOOR + 0.5, 24.5));
		ClientSteps.Click(context, InputConstants.MOUSE_BUTTON_RIGHT);
		ClientSteps.Check(context, "the client lowers the block", () -> HeightAt(slab.above()) == -8);
		ClientSteps.Aim(context, new Vec3(0.5, FLOOR + 0.8, 25.0));
		ClientSteps.Shoot(context, "slab-5-outline");
		ClientSteps.Give(context, server, connection, "air");
		context.getInput().holdMouseFor(InputConstants.MOUSE_BUTTON_LEFT, 2);
		ClientSteps.Check(context, "the lower half was hit", () -> ClientSteps.ClientLevel().getBlockState(slab.above()).isAir());
		ClientSteps.Check(context, "the slab remains", () -> !ClientSteps.ClientLevel().getBlockState(slab).isAir());
	}

	/** A block that is placed against a wall stays there, although there is a slab below. */
	private static void PlaceOnWall(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		server.runCommand("fill -1 -60 39 3 -59 39 dirt");
		server.runCommand("fill 0 -60 40 2 -60 40 smooth_stone_slab");
		server.runCommand("tp @a 0.5 -60 43.5");
		ClientSteps.Give(context, server, connection, "stone");
		ClientSteps.Aim(context, new Vec3(0.5, FLOOR + 1.2, 40.0));
		ClientSteps.Click(context, InputConstants.MOUSE_BUTTON_RIGHT);
		BlockPos placed = new BlockPos(0, FLOOR + 1, 40);
		ClientSteps.Check(context, "the block is at the wall", () -> ClientSteps.ClientLevel().getBlockState(placed).is(Blocks.STONE) && HeightAt(placed) == 0);
		ClientSteps.PlaceOnServer(server, "stone", new BlockPos(2, FLOOR, 40), Direction.UP);
		ClientSteps.View(context, server, connection, "slab-9-wall", "1.5 -59 44.5 180 15");
	}

	private static void PushWithPiston(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		server.runCommand("fill 0 -60 32 3 -60 32 smooth_stone_slab");
		server.runOnServer(minecraft -> minecraft.getPlayerList().getPlayers().getFirst().snapTo(2.0, -58.0, 32.5, 90.0F, 0.0F));
		server.runOnServer(minecraft -> minecraft.getPlayerList().getPlayers().getFirst().setYHeadRot(90.0F));
		ClientSteps.PlaceOnServer(server, "piston", new BlockPos(0, FLOOR, 32), Direction.UP);
		ClientSteps.PlaceOnServer(server, "stone", new BlockPos(1, FLOOR, 32), Direction.UP);
		ClientSteps.PlaceOnServer(server, "end_rod", new BlockPos(1, FLOOR + 1, 32), Direction.UP, 0.3, 0.3);
		ClientSteps.PlaceOnServer(server, "end_rod", new BlockPos(1, FLOOR + 1, 32), Direction.UP, -0.3, -0.3);
		ClientSteps.View(context, server, connection, "slab-6-before-push", "1.5 -57.5 36.5 180 25");
		server.runCommand("gamemode spectator @a");
		server.runCommand("setblock -1 -59 32 redstone_block");
		context.waitTick();
		for (int tick = 0; tick < 4; tick++) {
			context.takeScreenshot(TestScreenshotOptions.of("slab-7-push-" + tick).disableCounterPrefix());
			context.waitTick();
		}

		PartCell moved = context.computeOnClient(minecraft -> PartStorage.Cell(ClientSteps.ClientLevel(), new BlockPos(2, FLOOR + 1, 32)));
		boolean isComplete = moved.Main() != null && moved.Main().state().is(Blocks.STONE) && moved.MainShift().getY() == -8 && moved.Parts().size() == 2;
		if (!isComplete) {
			throw new AssertionError("The client shows the pushed block wrongly");
		}
	}

	private static int HeightAt(BlockPos pos) {
		return PartStorage.Cell(ClientSteps.ClientLevel(), pos).MainShift().getY();
	}
}
