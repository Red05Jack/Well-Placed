package dev.wellplaced.test;

import java.util.function.BooleanSupplier;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Steps that all client tests share. */
final class ClientSteps {
	private ClientSteps() {
	}

	/** Whether the test should run. The environment variable WELLPLACED_CLIENT_TEST can limit the run to some test classes. */
	static boolean IsSelected(Class<?> test) {
		String selected = System.getenv("WELLPLACED_CLIENT_TEST");
		return selected == null || selected.isEmpty() || List.of(selected.split(",")).contains(test.getSimpleName());
	}

	static void Give(ClientGameTestContext context, TestServerContext server, TestServerConnection connection, String item) {
		server.runCommand("item replace entity @a weapon.mainhand with " + item);
		connection.waitForClientboundPackets();
		context.waitTicks(2);
	}

	/** Places a block at once, as if the player had clicked the middle of the face where the block really is. */
	static void PlaceOnServer(TestServerContext server, String item, BlockPos pos, Direction face) {
		PlaceOnServer(server, item, pos, face, 0.0, 0.0);
	}

	/** The two distances move the click away from the middle of the face, along x or z first and along z or y second. */
	static void PlaceOnServer(TestServerContext server, String item, BlockPos pos, Direction face, double u, double v) {
		server.runOnServer(minecraft -> {
			ServerPlayer player = minecraft.getPlayerList().getPlayers().getFirst();
			ServerLevel level = player.level();
			ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(item)));
			AABB box = level.getBlockState(pos).getShape(level, pos).bounds().move(pos);
			Vec3 half = new Vec3(box.getXsize() / 2.0, box.getYsize() / 2.0, box.getZsize() / 2.0);
			Vec3 side = switch (face.getAxis()) {
				case X -> new Vec3(0.0, v, u);
				case Y -> new Vec3(u, 0.0, v);
				case Z -> new Vec3(u, v, 0.0);
			};
			Vec3 location = box.getCenter().add(face.getUnitVec3().multiply(half)).add(side);
			player.setItemInHand(InteractionHand.MAIN_HAND, stack);
			BlockHitResult hit = new BlockHitResult(location, face, pos, false);
			InteractionResult result = player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND, hit);
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			if (!result.consumesAction()) {
				throw new IllegalStateException(item + " was not placed at " + pos);
			}
		});
	}

	/** Clicks the top of a step. The location is relative to the block space. */
	static void PlaceOnServer(TestServerContext server, String item, BlockPos pos, Vec3 location) {
		ClickOnServer(server, item, pos, Direction.UP, location);
	}

	/** Places a block at once by clicking a location, which is relative to the block space. */
	static void ClickOnServer(TestServerContext server, String item, BlockPos pos, Direction face, Vec3 location) {
		server.runOnServer(minecraft -> {
			ServerPlayer player = minecraft.getPlayerList().getPlayers().getFirst();
			ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(item)));
			player.setItemInHand(InteractionHand.MAIN_HAND, stack);
			BlockHitResult hit = new BlockHitResult(location.add(Vec3.atLowerCornerOf(pos)), face, pos, false);
			InteractionResult result = player.gameMode.useItemOn(player, player.level(), stack, InteractionHand.MAIN_HAND, hit);
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			if (!result.consumesAction()) {
				throw new IllegalStateException(item + " was not placed at " + pos);
			}
		});
	}

	static void Click(ClientGameTestContext context, int button) {
		context.getInput().pressMouse(button);
		context.waitTicks(10);
	}

	static void Aim(ClientGameTestContext context, Vec3 target) {
		context.waitTicks(2);
		Vec3 delta = context.computeOnClient(minecraft -> target.subtract(minecraft.player.getEyePosition()));
		float yaw = (float) Math.toDegrees(-Math.atan2(delta.x, delta.z));
		float pitch = (float) Math.toDegrees(-Math.atan2(delta.y, delta.horizontalDistance()));
		context.getInput().lookAt(yaw, pitch);
		context.waitTicks(2);
	}

	/** Flames appear at random, so wait for one before the screenshot. */
	static void AwaitFlame(ClientGameTestContext context) {
		context.waitTicks(20);
		context.waitFor(minecraft -> !minecraft.particleEngine.countParticles().endsWith("T 0"), 400);
	}

	static void Shoot(ClientGameTestContext context, String name) {
		context.waitTicks(3);
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}

	/** Takes a picture from the place. */
	static void View(ClientGameTestContext context, TestServerContext server, TestServerConnection connection, String name, String place) {
		server.runCommand("gamemode spectator @a");
		server.runCommand("tp @a " + place);
		connection.waitForClientboundPackets();
		context.waitTicks(10);
		connection.waitForChunksRender();
		Shoot(context, name);
		server.runCommand("gamemode creative @a");
	}

	static void Check(ClientGameTestContext context, String description, BooleanSupplier condition) {
		try {
			context.waitFor(minecraft -> condition.getAsBoolean(), 60);
		} catch (AssertionError e) {
			context.takeScreenshot("failed");
			throw new AssertionError("Failed: " + description, e);
		}
	}

	static Level ClientLevel() {
		return Minecraft.getInstance().level;
	}
}
