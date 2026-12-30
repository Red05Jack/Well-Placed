package dev.wellplaced.test;

import dev.wellplaced.part.PartStorage;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Looks at towers and levers on slabs and stairs, at fences with flowers, and at mixed slabs. */
public class TowerClientTest implements FabricClientGameTest {
	private static final int FLOOR = -60;
	private static final int LEFT_BUTTON = 1;
	private static final int RIGHT_BUTTON = 3;
	private static final String UPRIGHT_SLAB = "wellplaced:minecraft/oak_vertical_slab[facing=north]";
	private static final BlockPos FLOWER_LAST = new BlockPos(0, FLOOR, 24);
	private static final BlockPos FENCE_LAST = new BlockPos(3, FLOOR, 24);
	private static final BlockPos LYING_SLAB = new BlockPos(0, FLOOR, 32);

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!ClientSteps.IsSelected(TowerClientTest.class)) {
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
			server.runCommand("tp @a 3.5 -54 14.5 180 25");
			BuildTowers(server);
			BuildLevers(server);
			BuildFlowers(server);
			ClientSteps.View(context, server, connection, "tower-1-standing", "4 -58 5.5 180 15");
			ClientSteps.View(context, server, connection, "tower-2-side", "-2.5 -58 2.5 -120 15");
			ClientSteps.View(context, server, connection, "tower-3-hanging", "12 -59 4.5 180 -5");
			ClientSteps.View(context, server, connection, "tower-4-levers", "3 -57 16 180 35");
			ClientSteps.View(context, server, connection, "tower-5-flowers", "2 -58 27 180 35");
			MineLever(context, server, connection);
			for (BlockPos pos : new BlockPos[] {FLOWER_LAST, FENCE_LAST}) {
				ClientSteps.Check(context, "the fence is the main block at " + pos, () -> ClientSteps.ClientLevel().getBlockState(pos).is(Blocks.OAK_FENCE));
				ClientSteps.Check(context, "the flower is still at " + pos, () -> IsPart(pos, Blocks.POPPY));
			}

			MixSlabs(context, server, connection);
			ClientSteps.View(context, server, connection, "tower-6-mixed", "0.5 -58 35 180 35");
			save = world.getWorldSave();
		}

		try (TestSingleplayerContext world = save.open()) {
			world.getConnection().waitForChunksRender();
			ClientSteps.View(context, world.getServer(), world.getConnection(), "tower-7-reloaded", "4 -58 5.5 180 15");
			ClientSteps.View(context, world.getServer(), world.getConnection(), "tower-8-levers-reloaded", "3 -57 16 180 35");
		}
	}

	/** Builds the same towers on a slab and on a stair. */
	private static void BuildTowers(TestServerContext server) {
		String[][] towers = {{"iron_chain", "iron_chain", "lantern"}, {"end_rod", "end_rod", "torch"}, {"iron_chain", "oak_fence"}};
		int x = 0;
		for (String[] tower : towers) {
			for (String base : new String[] {"smooth_stone_slab", "oak_stairs[facing=north]"}) {
				server.runCommand("setblock " + x + " -60 0 " + base);
				double z = base.startsWith("oak") ? 0.75 : 0.5;
				Stack(server, tower, new BlockPos(x, FLOOR, 0), Direction.UP, z);
				server.runCommand("setblock " + (x + 9) + " -57 0 " + (base.startsWith("oak") ? "oak_stairs[facing=north,half=top]" : "smooth_stone_slab[type=top]"));
				if (!tower[1].equals("oak_fence")) {
					String[] hanging = {tower[0], tower[1], "lantern"};
					Stack(server, tower[0].equals("end_rod") ? new String[] {"end_rod", "end_rod"} : hanging, new BlockPos(x + 9, FLOOR + 3, 0), Direction.DOWN, z);
				}

				x++;
			}
		}

		server.runCommand("setblock 7 -60 0 smooth_stone_slab");
		ClientSteps.PlaceOnServer(server, "oak_fence", new BlockPos(7, FLOOR, 0), Direction.UP);
		ClientSteps.PlaceOnServer(server, "oak_fence", new BlockPos(7, FLOOR + 1, 0), Direction.UP);
		ClientSteps.PlaceOnServer(server, "torch", new BlockPos(7, FLOOR + 2, 0), Direction.UP);
	}

	/** Puts each block on the middle of the end of the one before. */
	private static void Stack(TestServerContext server, String[] tower, BlockPos base, Direction up, double z) {
		ClientSteps.ClickOnServer(server, tower[0], base, up, new Vec3(0.5, 0.5, z));
		for (int index = 1; index < tower.length; index++) {
			ClientSteps.ClickOnServer(server, tower[index], base.relative(up, index - 1), up, new Vec3(0.5, up == Direction.UP ? 1.5 : -0.5, z));
		}
	}

	/** Builds levers on, below, and beside slabs and stairs. */
	private static void BuildLevers(TestServerContext server) {
		server.runCommand("setblock 0 -60 12 oak_stairs[facing=north]");
		ClientSteps.ClickOnServer(server, "lever", new BlockPos(0, FLOOR, 12), Direction.UP, new Vec3(0.5, 0.5, 0.75));
		server.runCommand("setblock 2 -60 12 smooth_stone_slab");
		ClientSteps.ClickOnServer(server, "lever", new BlockPos(2, FLOOR, 12), Direction.SOUTH, new Vec3(0.5, 0.25, 1.0));
		server.runCommand("setblock 4 -60 12 smooth_stone_slab[type=top]");
		ClientSteps.ClickOnServer(server, "lever", new BlockPos(4, FLOOR, 12), Direction.SOUTH, new Vec3(0.5, 0.75, 1.0));
		server.runCommand("setblock 6 -60 12 " + UPRIGHT_SLAB);
		ClientSteps.ClickOnServer(server, "lever", new BlockPos(6, FLOOR, 12), Direction.UP, new Vec3(0.5, 1.0, 0.25));
		server.runCommand("setblock 7 -60 12 stone");
		ClientSteps.ClickOnServer(server, "lever", new BlockPos(7, FLOOR, 12), Direction.SOUTH, new Vec3(0.5, 0.5, 1.0));
	}

	/** Builds a fence and a flower in both orders. */
	private static void BuildFlowers(TestServerContext server) {
		for (BlockPos pos : new BlockPos[] {FLOWER_LAST, FENCE_LAST}) {
			boolean isFenceFirst = pos == FLOWER_LAST;
			ClientSteps.PlaceOnServer(server, isFenceFirst ? "oak_fence" : "poppy", pos.below(), new Vec3(0.5, 1.0, isFenceFirst ? 0.5 : 0.8));
			ClientSteps.PlaceOnServer(server, isFenceFirst ? "poppy" : "oak_fence", pos.below(), new Vec3(0.5, 1.0, isFenceFirst ? 0.9 : 0.2));
		}
	}

	/** Looks at the cracks on a lever that lies across the side of a slab. */
	private static void MineLever(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		server.runCommand("gamemode survival @a");
		server.runCommand("effect give @a mining_fatigue 60 2 true");
		server.runCommand("tp @a 2.5 -60 15 180 45");
		connection.waitForClientboundPackets();
		ClientSteps.Aim(context, new Vec3(2.5, FLOOR + 0.25, 13.15));
		ClientSteps.Shoot(context, "tower-9-lever");
		context.getInput().holdMouse(LEFT_BUTTON);
		context.waitTicks(90);
		ClientSteps.Shoot(context, "tower-10-cracks");
		context.getInput().releaseMouse(LEFT_BUTTON);
		server.runCommand("effect clear @a");
		server.runCommand("gamemode creative @a");
	}

	/** Mixes a lying slab with real clicks, with and without sneaking. */
	private static void MixSlabs(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		server.runCommand("tp @a 0.5 -60 34.5 180 30");
		connection.waitForClientboundPackets();
		for (int index = 0; index < 2; index++) {
			BlockPos pos = LYING_SLAB.east(index * 2);
			server.runCommand("setblock " + pos.getX() + " " + FLOOR + " " + pos.getZ() + " smooth_stone_slab");
			ClientSteps.Give(context, server, connection, "oak_slab");
			ClientSteps.Aim(context, new Vec3(pos.getX() + 0.5, FLOOR + 0.5, pos.getZ() + 0.5));
			if (index == 1) {
				context.getInput().holdKey(options -> options.keyShift);
				context.waitTicks(5);
				ClientSteps.Aim(context, new Vec3(pos.getX() + 0.5, FLOOR + 0.5, pos.getZ() + 0.5));
			}

			ClientSteps.Click(context, RIGHT_BUTTON);
			context.getInput().releaseKey(options -> options.keyShift);
			ClientSteps.Check(context, "mixed slab " + index, () -> IsPart(pos, Blocks.OAK_SLAB));
		}
	}

	private static boolean IsPart(BlockPos pos, Block block) {
		return PartStorage.Cell(ClientSteps.ClientLevel(), pos).Parts().stream().anyMatch(part -> part.state().is(block));
	}
}
