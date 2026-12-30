package dev.wellplaced.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.wellplaced.part.PartStorage;
import dev.wellplaced.slab.VerticalMode;
import dev.wellplaced.slab.VerticalSlabBlock;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Looks at upright slabs and uses the key that switches the mode. */
public class VerticalSlabClientTest implements FabricClientGameTest {
	private static final int FLOOR = -60;
	private static final String[] SLABS = {"oak_slab", "smooth_stone_slab", "sandstone_slab", "quartz_slab", "brick_slab", "cut_copper_slab", "bamboo_mosaic_slab"};

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!ClientSteps.IsSelected(VerticalSlabClientTest.class)) {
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
			BuildRows(server);
			ClientSteps.View(context, server, connection, "vertical-1-front", "3.5 -57 6.5 180 25");
			ClientSteps.View(context, server, connection, "vertical-2-behind", "3.5 -57 -5.5 0 25");
			BuildScene(server);
			ClientSteps.View(context, server, connection, "vertical-3-scene", "3.5 -57 17 180 25");
			ClientSteps.View(context, server, connection, "vertical-4-scene-side", "9 -57 15 125 25");
			PlaceByHand(context, server, connection);
		}

		try (TestSingleplayerContext world = save.open()) {
			world.getConnection().waitForChunksRender();
			ClientSteps.Check(context, "the mode is still upright", () -> VerticalMode.IsActive(Minecraft.getInstance().player));
			ClientSteps.View(context, world.getServer(), world.getConnection(), "vertical-7-reloaded", "3.5 -57 17 180 25");
		}
	}

	/** One slab of each kind at the back and one at the front of its block space, and walls that are two blocks high. */
	private static void BuildRows(TestServerContext server) {
		for (int x = 0; x < SLABS.length; x++) {
			String name = "wellplaced:minecraft/" + SLABS[x].replace("_slab", "_vertical_slab");
			server.runCommand("setblock " + x + " -60 0 " + name + "[facing=north]");
			server.runCommand("setblock " + x + " -59 0 " + name + "[facing=north]");
			server.runCommand("setblock " + x + " -60 2 " + name + "[facing=" + (x % 2 == 0 ? "east" : "south") + "]");
		}
	}

	private static void BuildScene(TestServerContext server) {
		server.runOnServer(minecraft -> VerticalMode.Set(minecraft.getPlayerList().getPlayers().getFirst(), true));
		server.runCommand("tp @a 3.5 -56 20.5 180 25");
		server.runCommand("fill 0 -60 12 7 -60 12 stone_slab");
		BlockPos ground = new BlockPos(0, FLOOR, 12);
		for (int x = 0; x < 8; x++) {
			ClientSteps.PlaceOnServer(server, "oak_slab", ground.east(x), Direction.UP, 0.0, -0.3);
		}

		BlockPos wall = ground.above();
		ClientSteps.PlaceOnServer(server, "oak_slab", wall, Direction.UP);
		ClientSteps.PlaceOnServer(server, "stone_bricks", wall.east(), Direction.UP);
		ClientSteps.PlaceOnServer(server, "brick_slab", wall.east(2), Direction.SOUTH);
		ClientSteps.PlaceOnServer(server, "oak_slab", wall.east(3), Direction.SOUTH);
		ClientSteps.PlaceOnServer(server, "flower_pot", ground.east(4), new Vec3(0.2, 0.5, 0.8));
		ClientSteps.PlaceOnServer(server, "candle", ground.east(4), new Vec3(0.8, 0.5, 0.8));
		ClientSteps.PlaceOnServer(server, "stone_button", wall.east(5), Direction.SOUTH, -0.25, 0.0);
		ClientSteps.PlaceOnServer(server, "item_frame", wall.east(6), Direction.SOUTH);
		ClientSteps.PlaceOnServer(server, "candle", wall.east(7), Direction.UP, 0.25, 0.0);
		ClientSteps.PlaceOnServer(server, "candle", wall.east(7), Direction.UP, -0.25, 0.0);
		server.runCommand("setblock 9 -60 12 wellplaced:minecraft/oak_vertical_slab[facing=north,waterlogged=true]");
		server.runCommand("setblock 8 -60 12 glass");
		server.runCommand("setblock 10 -60 12 glass");
		server.runCommand("setblock 9 -60 13 glass");
		server.runCommand("setblock 9 -60 11 glass");
	}

	/** The key, a real click, and the outline of one half of a mixed block. */
	private static void PlaceByHand(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		server.runOnServer(minecraft -> VerticalMode.Set(minecraft.getPlayerList().getPlayers().getFirst(), false));
		server.runCommand("setblock 0 -60 24 stone");
		server.runCommand("tp @a 0.5 -60 26.6");
		BlockPos pos = new BlockPos(0, FLOOR + 1, 24);
		ClientSteps.Give(context, server, connection, "oak_slab");
		context.getInput().pressKey(InputConstants.KEY_V);
		context.waitTicks(3);
		ClientSteps.Check(context, "the key switches the mode", () -> VerticalMode.IsActive(Minecraft.getInstance().player));
		ClientSteps.Aim(context, new Vec3(0.5, FLOOR + 1.0, 24.2));
		ClientSteps.Click(context, InputConstants.MOUSE_BUTTON_RIGHT);
		ClientSteps.Shoot(context, "vertical-5-by-hand");
		ClientSteps.Check(context, "the slab stands upright", () -> ClientSteps.ClientLevel().getBlockState(pos).getBlock() instanceof VerticalSlabBlock);
		ClientSteps.Give(context, server, connection, "stone_slab");
		ClientSteps.Aim(context, new Vec3(0.5, FLOOR + 1.5, 24.5));
		ClientSteps.Click(context, InputConstants.MOUSE_BUTTON_RIGHT);
		ClientSteps.Shoot(context, "vertical-6-mixed-outline");
		ClientSteps.Check(context, "there are two halves", () -> PartStorage.Cell(ClientSteps.ClientLevel(), pos).Parts().size() == 1);
		ClientSteps.Give(context, server, connection, "air");
		context.getInput().holdMouseFor(InputConstants.MOUSE_BUTTON_LEFT, 2);
		ClientSteps.Check(context, "only the front half was mined", () ->
			PartStorage.Cell(ClientSteps.ClientLevel(), pos).IsEmpty() && ClientSteps.ClientLevel().getBlockState(pos).getBlock() instanceof VerticalSlabBlock
		);
	}
}
