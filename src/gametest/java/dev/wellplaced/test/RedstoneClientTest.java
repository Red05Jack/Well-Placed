package dev.wellplaced.test;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Looks at redstone dust on slabs and stairs. */
public class RedstoneClientTest implements FabricClientGameTest {
	private static final int FLOOR = -60;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!ClientSteps.IsSelected(RedstoneClientTest.class)) {
			return;
		}

		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.runCommand("time set noon");
			server.runCommand("gamerule minecraft:advance_time false");
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamemode creative @a");
			server.runCommand("tp @a 3.5 -54 8.5 180 25");
			BuildSlabs(server);
			BuildStairs(server);
			BuildUprightSlabs(server);
			ClientSteps.View(context, server, connection, "redstone-1-slabs", "2.5 -57.5 5 180 30");
			ClientSteps.View(context, server, connection, "redstone-2-slabs-side", "-2.5 -58 3 -130 30");
			ClientSteps.View(context, server, connection, "redstone-3-stairs", "3 -56 14.5 180 30");
			ClientSteps.View(context, server, connection, "redstone-4-stairs-side", "-1.5 -57 13 -130 30");
			ClientSteps.View(context, server, connection, "redstone-5-stairs-behind", "10 -56 13 135 30");
			ClientSteps.View(context, server, connection, "redstone-6-upright", "3 -57 22.5 180 35");
			ClientSteps.View(context, server, connection, "redstone-7-upright-side", "-1.5 -57 21 -130 35");
		}
	}

	/** Ground, lower slab, lower slab, full block, upper slab, ground, and a wall behind a slab. */
	private static void BuildSlabs(TestServerContext server) {
		server.runCommand("setblock 1 -60 0 smooth_stone_slab");
		server.runCommand("setblock 2 -60 0 smooth_stone_slab");
		server.runCommand("setblock 3 -60 0 stone");
		server.runCommand("setblock 4 -60 0 smooth_stone_slab[type=top]");
		server.runCommand("fill 2 -60 -1 2 -59 -1 stone");
		for (int x = 1; x <= 4; x++) {
			ClientSteps.PlaceOnServer(server, "redstone", new BlockPos(x, FLOOR, 0), Direction.UP);
		}

		ClientSteps.PlaceOnServer(server, "redstone", new BlockPos(2, FLOOR + 1, -1), Direction.UP);
		ClientSteps.PlaceOnServer(server, "redstone", new BlockPos(0, FLOOR - 1, 0), Direction.UP);
		ClientSteps.PlaceOnServer(server, "redstone", new BlockPos(5, FLOOR - 1, 0), Direction.UP);
		ClientSteps.PlaceOnServer(server, "redstone", new BlockPos(1, FLOOR - 1, 1), Direction.UP);
		server.runCommand("setblock -1 -60 0 redstone_block");
	}

	/** Dust that crosses upright slabs lengthwise, and one that only touches the ground on one side. */
	private static void BuildUprightSlabs(TestServerContext server) {
		server.runCommand("setblock -1 -60 18 redstone_block");
		String[] facings = {"north", "north", "south", "west"};
		for (int index = 0; index < facings.length; index++) {
			int x = index < 2 ? 1 + index : 2 * index;
			server.runCommand("setblock " + x + " -60 18 wellplaced:minecraft/oak_vertical_slab[facing=" + facings[index] + "]");
			ClientSteps.PlaceOnServer(server, "redstone", new BlockPos(x, FLOOR, 18), Direction.UP);
		}

		for (int x : new int[] {0, 3, 5, 7}) {
			ClientSteps.PlaceOnServer(server, "redstone", new BlockPos(x, FLOOR - 1, 18), Direction.UP);
		}
	}

	/** A staircase, a single stair with dust on all sides, and both corner shapes. */
	private static void BuildStairs(TestServerContext server) {
		for (int step = 0; step < 3; step++) {
			server.runCommand("setblock " + (1 + step) + " " + (FLOOR + step) + " 8 oak_stairs[facing=east]");
			ClientSteps.PlaceOnServer(server, "redstone", new BlockPos(1 + step, FLOOR + step, 8), Direction.UP);
		}

		ClientSteps.PlaceOnServer(server, "redstone", new BlockPos(0, FLOOR - 1, 8), Direction.UP);
		server.runCommand("setblock -1 -60 8 redstone_block");
		String[] shapes = {"straight", "outer_left", "inner_right"};
		for (int index = 0; index < shapes.length; index++) {
			int x = 1 + index * 4;
			server.runCommand("setblock " + x + " -60 11 oak_stairs[facing=north,shape=" + shapes[index] + "] strict");
			ClientSteps.PlaceOnServer(server, "redstone", new BlockPos(x, FLOOR, 11), Direction.UP);
			for (Direction direction : Direction.Plane.HORIZONTAL) {
				ClientSteps.PlaceOnServer(server, "redstone", new BlockPos(x, FLOOR - 1, 11).relative(direction), Direction.UP);
			}
		}
	}
}
