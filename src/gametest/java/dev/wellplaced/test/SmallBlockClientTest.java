package dev.wellplaced.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.wellplaced.part.Part;
import dev.wellplaced.part.PartStorage;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Shares block spaces between small blocks with real mouse input and takes screenshots. */
public class SmallBlockClientTest implements FabricClientGameTest {
	private static final int FLOOR = -60;
	private static final BlockPos STONE = new BlockPos(0, FLOOR, 0);
	private static final BlockPos SOIL = new BlockPos(2, FLOOR, 0);
	private static final BlockPos CEILING = new BlockPos(-2, FLOOR + 3, 0);
	private static final BlockPos WALL = new BlockPos(-2, FLOOR, 0);

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!ClientSteps.IsSelected(SmallBlockClientTest.class)) {
			return;
		}

		context.getInput().resizeWindow(1280, 720);
		TestWorldSave save;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			save = world.getWorldSave();
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			Prepare(server);
			FillFloor(context, server, connection);
			FillSoil(context, server, connection);
			FillCeilingAndWall(context, server, connection);
			MineAndPick(context, server, connection);
		}

		try (TestSingleplayerContext world = save.open()) {
			world.getConnection().waitForChunksRender();
			context.waitTicks(20);
			ClientSteps.Shoot(context, "small-6-reloaded");
			ClientSteps.Check(context, "two blocks after reloading", () -> Count(STONE.above()) == 2);
		}
	}

	private static void Prepare(TestServerContext server) {
		server.runCommand("time set noon");
		server.runCommand("gamerule minecraft:advance_time false");
		server.runCommand("gamemode survival @a");
		server.runCommand("difficulty peaceful");
		server.runCommand("setblock 0 -60 0 stone");
		server.runCommand("setblock 2 -60 0 grass_block");
		server.runCommand("setblock -2 -57 0 stone");
		server.runCommand("setblock -2 -60 0 stone");
	}

	private static void FillFloor(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		server.runCommand("tp @a 0.5 -60 2.6");
		PutOnTop(context, server, connection, "candle", STONE, 0.2, 0.2);
		// The blocks at the back come first, because the others hide the free places.
		PutOnTop(context, server, connection, "torch", STONE, 0.95, 0.1);
		PutOnTop(context, server, connection, "flower_pot", STONE, 0.9, 0.9);
		PutOnTop(context, server, connection, "lantern", STONE, 0.1, 0.95);
		ClientSteps.Check(context, "four blocks on the stone", () -> Count(STONE.above()) == 4);
		ClientSteps.Shoot(context, "small-1-floor");
	}

	private static void FillSoil(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		server.runCommand("tp @a 2.5 -60 2.6");
		PutOnTop(context, server, connection, "candle", SOIL, 0.1, 0.9);
		PutOnTop(context, server, connection, "poppy", SOIL, 0.9, 0.1);
		PutOnTop(context, server, connection, "short_grass", SOIL, 0.9, 0.9);
		ClientSteps.Check(context, "three blocks on the soil", () -> Count(SOIL.above()) == 3);
		ClientSteps.Shoot(context, "small-2-soil");
	}

	private static void FillCeilingAndWall(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		server.runCommand("tp @a -1.5 -60 2.6");
		Put(context, server, connection, "iron_chain", Vec3.atLowerCornerOf(CEILING).add(0.3, 0.0, 0.8));
		Put(context, server, connection, "lantern", Vec3.atLowerCornerOf(CEILING).add(0.9, 0.0, 0.9));
		ClientSteps.Check(context, "two blocks below the ceiling", () -> Count(CEILING.below()) == 2);
		Part chain = context.computeOnClient(minecraft -> Find(CEILING.below(), Blocks.IRON_CHAIN));
		Vec3 end = chain.Bounds().getCenter().subtract(0.0, 0.5, 0.0).add(Vec3.atLowerCornerOf(CEILING.below()));
		server.runCommand("tp @a -1.5 -60 1.6");
		Put(context, server, connection, "lantern", end);
		ClientSteps.Check(context, "a lantern hangs from the chain", () -> Count(CEILING.below(2)) == 1);
		server.runCommand("tp @a -1.5 -60 2.6");
		Put(context, server, connection, "stone_button", Vec3.atLowerCornerOf(WALL).add(0.2, 0.8, 1.0));
		Put(context, server, connection, "stone_button", Vec3.atLowerCornerOf(WALL).add(0.8, 0.8, 1.0));
		ClientSteps.Check(context, "two buttons on the wall", () -> Count(WALL.south()) == 2);
		ClientSteps.Aim(context, Vec3.atCenterOf(WALL.above()));
		ClientSteps.Shoot(context, "small-3-ceiling");
	}

	private static void MineAndPick(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		server.runCommand("tp @a 0.5 -60 2.6");
		ClientSteps.Give(context, server, connection, "air");
		AimAt(context, STONE.above(), Blocks.LANTERN);
		context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(40);
		ClientSteps.Shoot(context, "small-4-cracks");
		context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);

		server.runCommand("gamemode creative @a");
		connection.waitForClientboundPackets();
		context.waitTicks(5);
		AimAt(context, STONE.above(), Blocks.FLOWER_POT);
		ClientSteps.Click(context, InputConstants.MOUSE_BUTTON_MIDDLE);
		ClientSteps.Check(context, "the pot was picked", () -> Minecraft.getInstance().player.getMainHandItem().is(Items.FLOWER_POT));

		// The lantern stands in front of the candle, which is the main block.
		for (Block block : List.of(Blocks.LANTERN, Blocks.CANDLE)) {
			AimAt(context, STONE.above(), block);
			context.getInput().holdMouseFor(InputConstants.MOUSE_BUTTON_LEFT, 2);
			ClientSteps.Check(context, block + " is gone", () -> PartStorage.Items(ClientSteps.ClientLevel(), STONE.above()).stream()
				.noneMatch(item -> item.state().is(block)));
			context.waitTicks(10);
		}

		ClientSteps.Check(context, "two blocks remain", () -> Count(STONE.above()) == 2);
		ClientSteps.Shoot(context, "small-5-main-mined");
	}

	private static void PutOnTop(
		ClientGameTestContext context, TestServerContext server, TestServerConnection connection, String item, BlockPos support, double x, double z
	) {
		Put(context, server, connection, item, Vec3.atLowerCornerOf(support).add(x, 1.0, z));
	}

	private static void Put(ClientGameTestContext context, TestServerContext server, TestServerConnection connection, String item, Vec3 target) {
		ClientSteps.Give(context, server, connection, item);
		ClientSteps.Aim(context, target);
		ClientSteps.Click(context, InputConstants.MOUSE_BUTTON_RIGHT);
		ClientSteps.Check(context, item + " was placed", () -> Minecraft.getInstance().player.getMainHandItem().isEmpty());
	}

	private static void AimAt(ClientGameTestContext context, BlockPos pos, Block block) {
		ClientSteps.Aim(context, context.computeOnClient(minecraft -> Find(pos, block).Bounds().getCenter().add(Vec3.atLowerCornerOf(pos))));
	}

	private static Part Find(BlockPos pos, Block block) {
		return PartStorage.Items(ClientSteps.ClientLevel(), pos).stream().filter(item -> item.state().is(block)).findFirst().orElseThrow();
	}

	private static int Count(BlockPos pos) {
		return PartStorage.Items(ClientSteps.ClientLevel(), pos).size();
	}
}
