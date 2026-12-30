package dev.wellplaced.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.wellplaced.part.PartSlots;
import dev.wellplaced.part.PartStorage;
import dev.wellplaced.rules.Feature;
import dev.wellplaced.rules.RuleSet;
import dev.wellplaced.rules.Rules;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Plays the prototype with real mouse input, takes screenshots, and reloads the world. */
public class PartClientTest implements FabricClientGameTest {
	private static final BlockPos STAIR = new BlockPos(0, -60, 0);
	private static final BlockPos ABOVE = STAIR.above();
	private static final int WEST_SLOT = 6;
	private static final int EAST_SLOT = 7;
	private static final Vec3 WEST_STEP = new Vec3(0.25, -59.5, 0.75);
	private static final Vec3 EAST_STEP = new Vec3(0.75, -59.5, 0.75);

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!ClientSteps.IsSelected(PartClientTest.class)) {
			return;
		}

		context.getInput().resizeWindow(1280, 720);
		TestWorldSave save;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			save = world.getWorldSave();
			PlayThrough(context, world.getServer(), world.getConnection(), "single");
		}

		try (TestSingleplayerContext world = save.open()) {
			world.getConnection().waitForChunksRender();
			context.waitTicks(20);
			CheckFinalState(context);
			ClientSteps.Shoot(context, "single-6-reloaded");
		}

		try (TestDedicatedServerContext server = context.worldBuilder().createServer()) {
			try (TestDedicatedServerConnection connection = server.connect()) {
				PlayThrough(context, server, connection, "server");
			}

			// A new connection must receive the parts together with the chunk.
			try (TestDedicatedServerConnection connection = server.connect()) {
				connection.waitForChunksRender();
				context.waitTicks(20);
				CheckFinalState(context);
				ClientSteps.Shoot(context, "server-6-rejoined");
			}
		}
	}

	private static void PlayThrough(ClientGameTestContext context, TestServerContext server, TestServerConnection connection, String name) {
		connection.waitForChunksRender();
		server.runCommand("time set midnight");
		server.runCommand("gamemode survival @a");
		server.runCommand("difficulty peaceful");
		server.runCommand("fill -4 -60 -4 4 -56 4 air");
		server.runCommand("setblock 0 -60 0 oak_stairs[facing=north]");
		// A normal candle for comparison.
		server.runCommand("setblock 1 -60 0 smooth_stone_slab[type=double]");
		server.runCommand("setblock 1 -59 0 candle");
		server.runCommand("tp @a 0.5 -60 2.3");

		ClientSteps.Give(context, server, connection, "candle 5");
		ClientSteps.Aim(context, WEST_STEP);
		ClientSteps.Click(context, InputConstants.MOUSE_BUTTON_RIGHT);
		ClientSteps.Aim(context, EAST_STEP);
		ClientSteps.Click(context, InputConstants.MOUSE_BUTTON_RIGHT);
		ClientSteps.Check(context, "two candles on the client", () -> IsCandle(WEST_SLOT, false) && IsCandle(EAST_SLOT, false));
		ClientSteps.Check(context, "the stair is still a stair", () -> ClientSteps.ClientLevel().getBlockState(STAIR).is(Blocks.OAK_STAIRS));
		ClientSteps.Check(context, "three candles left", () -> Minecraft.getInstance().player.getMainHandItem().getCount() == 3);

		server.runCommand("effect give @a night_vision infinite 0 true");
		ClientSteps.Aim(context, Candle(context, EAST_SLOT));
		ClientSteps.Check(context, "crosshair hits the east candle", () -> TargetedSlot() == EAST_SLOT);
		ClientSteps.Shoot(context, name + "-1-placed");
		server.runCommand("effect clear @a");

		ClientSteps.Give(context, server, connection, "flint_and_steel");
		ClientSteps.Aim(context, Candle(context, WEST_SLOT));
		ClientSteps.Click(context, InputConstants.MOUSE_BUTTON_RIGHT);
		ClientSteps.Check(context, "only the west candle is lit", () -> IsCandle(WEST_SLOT, true) && IsCandle(EAST_SLOT, false));
		ClientSteps.Check(context, "light on the client", () -> ClientSteps.ClientLevel().getBrightness(LightLayer.BLOCK, ABOVE) == 2);
		ClientSteps.AwaitFlame(context);
		ClientSteps.Shoot(context, name + "-2-one-lit");

		ClientSteps.Aim(context, Candle(context, EAST_SLOT));
		ClientSteps.Click(context, InputConstants.MOUSE_BUTTON_RIGHT);
		ClientSteps.Check(context, "both candles are lit", () -> IsCandle(WEST_SLOT, true) && IsCandle(EAST_SLOT, true));
		ClientSteps.AwaitFlame(context);
		ClientSteps.Shoot(context, name + "-3-both-lit");

		server.runCommand("item replace entity @a weapon.mainhand with air");
		connection.waitForClientboundPackets();
		ClientSteps.Aim(context, Candle(context, WEST_SLOT));
		context.getInput().holdMouseFor(InputConstants.MOUSE_BUTTON_LEFT, 5);
		context.waitTicks(10);
		ClientSteps.Check(context, "only the lit east candle remains", () -> PartCount() == 1 && IsCandle(EAST_SLOT, true));
		ClientSteps.Check(context, "light of the remaining candle", () -> ClientSteps.ClientLevel().getBrightness(LightLayer.BLOCK, ABOVE) == 2);
		int dropped = server.computeOnServer(minecraftServer -> minecraftServer.overworld()
			.getEntities(EntityTypes.ITEM, new AABB(STAIR).inflate(3.0), entity -> entity.getItem().is(Items.CANDLE))
			.stream().mapToInt((ItemEntity entity) -> entity.getItem().getCount()).sum()
			+ minecraftServer.getPlayerList().getPlayers().getFirst().getInventory().countItem(Items.CANDLE));
		if (dropped != 1) {
			throw new AssertionError("Expected one dropped candle, found " + dropped);
		}

		ClientSteps.Shoot(context, name + "-4-one-mined");
		// Otherwise the player may pick up the candle later and have one too many.
		server.runCommand("kill @e[type=item]");
		server.runCommand("clear @a");

		ClientSteps.Give(context, server, connection, "candle 7");
		ClientSteps.Aim(context, WEST_STEP);
		ClientSteps.Click(context, InputConstants.MOUSE_BUTTON_RIGHT);
		ClientSteps.Check(context, "the new candle stands in the west", () -> PartCount() == 2 && IsCandle(WEST_SLOT, false) && IsCandle(EAST_SLOT, true));
		for (int count = 0; count < 3; count++) {
			ClientSteps.Aim(context, Candle(context, WEST_SLOT));
			ClientSteps.Click(context, InputConstants.MOUSE_BUTTON_RIGHT);
			ClientSteps.Aim(context, Candle(context, EAST_SLOT));
			ClientSteps.Click(context, InputConstants.MOUSE_BUTTON_RIGHT);
		}

		CheckFinalState(context);
		ClientSteps.Check(context, "no candle left", () -> Minecraft.getInstance().player.getMainHandItem().isEmpty());
		ClientSteps.AwaitFlame(context);
		ClientSteps.Shoot(context, name + "-5-eight-candles");
		server.runCommand("gamerule wellplaced:small_blocks false");
		ClientSteps.Check(context, "the client knows the rule", () -> !Rules.Of(ClientSteps.ClientLevel()).IsEnabled(Feature.SMALL_BLOCKS));
		server.runCommand("gamerule wellplaced:small_blocks true");
		ClientSteps.Check(context, "the client knows the changed rule", () -> Rules.Of(ClientSteps.ClientLevel()).equals(RuleSet.DEFAULT));
	}

	private static void CheckFinalState(ClientGameTestContext context) {
		ClientSteps.Check(
			context,
			"two groups of four candles",
			() -> PartCount() == 2 && IsCandle(WEST_SLOT, false) && IsCandle(EAST_SLOT, true) && Candles(WEST_SLOT) == 4 && Candles(EAST_SLOT) == 4
		);
		ClientSteps.Check(context, "the stair remains", () -> ClientSteps.ClientLevel().getBlockState(STAIR).is(Blocks.OAK_STAIRS));
		ClientSteps.Check(context, "light of four candles", () -> ClientSteps.ClientLevel().getBrightness(LightLayer.BLOCK, ABOVE) == 11);
	}

	private static int PartCount() {
		return PartStorage.Cell(ClientSteps.ClientLevel(), STAIR).Parts().size();
	}

	private static boolean IsCandle(int slot, boolean isLit) {
		BlockState state = PartStorage.State(ClientSteps.ClientLevel(), STAIR, slot);
		return state.is(Blocks.CANDLE) && state.getValue(CandleBlock.LIT) == isLit;
	}

	private static int Candles(int slot) {
		return PartStorage.State(ClientSteps.ClientLevel(), STAIR, slot).getValue(CandleBlock.CANDLES);
	}

	/** The middle of the candle in the slot. */
	private static Vec3 Candle(ClientGameTestContext context, int slot) {
		return context.computeOnClient(
			minecraft -> PartStorage.Cell(minecraft.level, STAIR).PartIn(slot).Bounds().getCenter().add(Vec3.atLowerCornerOf(STAIR))
		);
	}

	private static int TargetedSlot() {
		return Minecraft.getInstance().hitResult instanceof BlockHitResult hit ? PartSlots.PartSlotAt(ClientSteps.ClientLevel(), hit) : PartSlots.NONE;
	}
}
