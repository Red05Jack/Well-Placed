package dev.wellplaced.test;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Looks at two rows of fences, walls, panes, and gates. */
public class FenceClientTest implements FabricClientGameTest {
	private static final int FLOOR = -60;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!ClientSteps.IsSelected(FenceClientTest.class)) {
			return;
		}

		context.getInput().resizeWindow(1280, 720);
		TestWorldSave save;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.runCommand("time set noon");
			server.runCommand("gamerule minecraft:advance_time false");
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamemode creative @a");
			server.runCommand("tp @a 3.5 -54 8.5 180 25");
			BuildCorner(server, "oak_fence", "spruce_fence", 0);
			BuildCorner(server, "cobblestone_wall", "brick_wall", 5);
			BuildCorner(server, "glass_pane", "iron_bars", 10);
			BuildDecorated(server);
			ClientSteps.View(context, server, connection, "fence-1-fences", "2.5 -57.5 4.5 160 40");
			ClientSteps.View(context, server, connection, "fence-2-walls", "7.5 -57.5 4.5 160 40");
			ClientSteps.View(context, server, connection, "fence-3-panes", "12.5 -57.5 4.5 160 40");
			ClientSteps.View(context, server, connection, "fence-4-above", "3 -53 1.6 180 89");
			ClientSteps.View(context, server, connection, "fence-5-decorated", "2.5 -58 11.5 180 25");
			ClientSteps.View(context, server, connection, "fence-6-outline", "2.5 -59.5 9.4 180 40");
			BuildReported(server);
			ClientSteps.View(context, server, connection, "fence-8-posts", "2.5 -56.5 21.5 180 50");
			ClientSteps.View(context, server, connection, "fence-9-pane", "9 -56.5 21.5 160 50");
			BuildBoxes(server);
			ClientSteps.View(context, server, connection, "fence-12-boxes", "4 -54 30.5 180 70");
			ClientSteps.View(context, server, connection, "fence-10-levers", "14 -57 19.5 180 50");
			if (FabricLoader.getInstance().isModLoaded("deeperdarker")) {
				BuildSaplings(server);
				ClientSteps.View(context, server, connection, "fence-11-saplings", "21 -57.5 21 180 35");
			}

			save = world.getWorldSave();
		}

		try (TestSingleplayerContext world = save.open()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			ClientSteps.View(context, server, world.getConnection(), "fence-7-reloaded", "2.5 -58 11.5 180 25");
		}
	}

	/** Builds a corner with a second row outside, and a single fence at one end. */
	private static void BuildCorner(TestServerContext server, String first, String second, int x) {
		server.runCommand("setblock " + x + " -60 1 " + first);
		server.runCommand("setblock " + x + " -60 0 " + first);
		server.runCommand("setblock " + (x + 1) + " -60 0 " + first);
		server.runCommand("setblock " + (x + 2) + " -60 0 " + first);
		ClientSteps.ClickOnServer(server, second, new BlockPos(x + 1, FLOOR, 0), Direction.NORTH, new Vec3(0.5, 0.7, 0.3));
		ClientSteps.ClickOnServer(server, second, new BlockPos(x, FLOOR, 0), Direction.NORTH, new Vec3(0.8, 0.7, 0.4));
		ClientSteps.ClickOnServer(server, second, new BlockPos(x, FLOOR, 1), Direction.WEST, new Vec3(0.3, 0.7, 0.5));
	}

	/** Builds fences with flowers on both sides, a corner of panes with fences next to it, and pairs of levers. */
	private static void BuildReported(TestServerContext server) {
		for (int x = 0; x <= 5; x++) {
			server.runCommand("setblock " + x + " -60 18 oak_fence");
		}

		ClientSteps.ClickOnServer(server, "poppy", new BlockPos(1, FLOOR, 18), Direction.SOUTH, new Vec3(0.5, 0.7, 0.62));
		ClientSteps.ClickOnServer(server, "poppy", new BlockPos(2, FLOOR, 18), Direction.NORTH, new Vec3(0.5, 0.7, 0.38));
		ClientSteps.ClickOnServer(server, "poppy", new BlockPos(4, FLOOR, 18), Direction.SOUTH, new Vec3(0.5, 0.7, 0.62));
		for (int[] place : new int[][] {{8, 18}, {9, 18}, {9, 17}, {9, 16}}) {
			server.runCommand("setblock " + place[0] + " -60 " + place[1] + " glass_pane");
		}

		ClientSteps.ClickOnServer(server, "oak_fence", new BlockPos(9, FLOOR, 18), Direction.EAST, new Vec3(0.57, 0.7, 0.3));
		ClientSteps.ClickOnServer(server, "oak_fence", new BlockPos(9, FLOOR, 17), Direction.EAST, new Vec3(0.57, 0.7, 0.5));
		for (int x = 13; x <= 15; x++) {
			ClientSteps.PlaceOnServer(server, "lever", new BlockPos(x, FLOOR - 1, 17), new Vec3(0.5, 1.0, 0.5));
			ClientSteps.PlaceOnServer(server, "lever", new BlockPos(x, FLOOR - 1, 17), new Vec3(0.5, 1.0, 0.95));
		}
	}

	/** Builds three boxes of panes: with the fences first, with the panes first, and with fences on all sides. */
	private static void BuildBoxes(TestServerContext server) {
		for (int x : new int[] {0, 4, 8}) {
			server.runCommand("fill %d -60 26 %d -60 28 glass_pane".formatted(x, x + 2));
			server.runCommand("setblock %d -60 27 air".formatted(x + 1));
		}

		server.runCommand("fill 0 -60 28 2 -60 28 oak_fence");
		for (int x = 0; x <= 2; x++) {
			ClientSteps.ClickOnServer(server, "glass_pane", new BlockPos(x, FLOOR, 28), Direction.NORTH, new Vec3(0.5, 0.7, 0.375));
		}

		for (int start : new int[] {4, 8}) {
			for (int x = start; x <= start + 2; x++) {
				ClientSteps.ClickOnServer(server, "oak_fence", new BlockPos(x, FLOOR, 28), Direction.SOUTH, new Vec3(0.5, 0.7, 0.5625));
			}
		}

		for (int z = 27; z >= 26; z--) {
			ClientSteps.ClickOnServer(server, "oak_fence", new BlockPos(8, FLOOR, z), Direction.WEST, new Vec3(0.4375, 0.7, 0.5));
			ClientSteps.ClickOnServer(server, "oak_fence", new BlockPos(10, FLOOR, z), Direction.EAST, new Vec3(0.5625, 0.7, 0.5));
		}

		ClientSteps.ClickOnServer(server, "oak_fence", new BlockPos(9, FLOOR, 26), Direction.NORTH, new Vec3(0.5, 0.7, 0.4375));
	}

	/** Builds one, two, and four saplings in a block space. */
	private static void BuildSaplings(TestServerContext server) {
		int x = 19;
		for (int count : new int[] {1, 2, 4}) {
			server.runCommand("setblock " + x + " -61 18 sculk");
			for (int index = 0; index < count; index++) {
				Vec3 click = new Vec3(index % 2 == 0 ? 0.2 : 0.8, 1.0, index == 0 || index == 3 ? 0.2 : 0.8);
				ClientSteps.PlaceOnServer(server, "deeperdarker:echo_sapling", new BlockPos(x, FLOOR - 1, 18), click);
			}

			x += 2;
		}
	}

	/** Builds fences with small blocks next to them and on them, and two gates. */
	private static void BuildDecorated(TestServerContext server) {
		for (int x = 0; x <= 4; x++) {
			server.runCommand("setblock " + x + " -60 8 " + (x == 3 ? "oak_fence_gate" : "oak_fence"));
		}

		ClientSteps.PlaceOnServer(server, "torch", new BlockPos(1, FLOOR, 8), Direction.UP);
		ClientSteps.ClickOnServer(server, "flower_pot", new BlockPos(1, FLOOR, 8), Direction.SOUTH, new Vec3(0.2, 0.7, 0.62));
		ClientSteps.ClickOnServer(server, "candle", new BlockPos(1, FLOOR, 8), Direction.SOUTH, new Vec3(0.8, 0.7, 0.4));
		ClientSteps.ClickOnServer(server, "lantern", new BlockPos(2, FLOOR, 8), Direction.SOUTH, new Vec3(0.5, 0.7, 0.62));
	}
}
