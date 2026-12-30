package dev.wellplaced.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.wellplaced.client.SettingsScreen;
import dev.wellplaced.rules.Feature;
import dev.wellplaced.rules.NormalMode;
import dev.wellplaced.rules.Rules;
import dev.wellplaced.rules.RuleSet;
import java.io.IOException;
import java.util.List;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Uses the settings without a world, in a single player world, and on a server. */
public class SettingsClientTest implements FabricClientGameTest {
	private static final String FENCES = "gamerule.wellplaced.fence_rows";
	private static final String SLABS = "gamerule.wellplaced.vertical_slabs";

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!ClientSteps.IsSelected(SettingsClientTest.class)) {
			return;
		}

		context.getInput().resizeWindow(1280, 720);
		try {
			ShowDescription(context);
			ChangeFile(context);
			ChangeWorld(context);
		} finally {
			Rules.WriteSettings(RuleSet.DEFAULT);
		}

		ShowServer(context);
	}

	/** Shows the description in Mod Menu, if it is loaded. The project does not contain Mod Menu while it is tested. */
	private static void ShowDescription(ClientGameTestContext context) {
		if (!FabricLoader.getInstance().isModLoaded("modmenu")) {
			return;
		}

		context.setScreen(SettingsClientTest::ModList);
		context.waitTicks(5);
		context.runOnClient(minecraft -> Widgets(minecraft).filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow()
			.setValue("Well Placed"));
		context.waitTicks(5);
		context.getInput().setCursorPos(200, 260);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(5);
		ClientSteps.Shoot(context, "settings-0-description");
		context.runOnClient(minecraft -> minecraft.gui.setScreen(null));
	}

	/** Creates the screen of Mod Menu. */
	private static Screen ModList() {
		try {
			return (Screen) Class.forName("com.terraformersmc.modmenu.api.ModMenuApi").getMethod("createModsScreen", Screen.class).invoke(null, (Object) null);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Mod Menu has changed", e);
		}
	}

	/** Changes the file in the main menu. */
	private static void ChangeFile(ClientGameTestContext context) {
		Open(context);
		ClientSteps.Shoot(context, "settings-1-main-menu");
		ClickSwitch(context, FENCES);
		ClientSteps.Check(context, "The file was not written", () -> !ReadFile().IsEnabled(Feature.FENCE_ROWS));
		context.clickScreenButton("gui.done");
	}

	/** Changes a world and checks that the file of the main menu applies to it. */
	private static void ChangeWorld(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			ClientSteps.Check(context, "The world ignores the file", () -> !Rules.Of(ClientSteps.ClientLevel()).IsEnabled(Feature.FENCE_ROWS));
			Open(context);
			ClickSwitch(context, FENCES);
			ClickSwitch(context, SLABS);
			ClickSwitch(context, "wellplaced.settings.normal");
			ClientSteps.Shoot(context, "settings-2-world");
			world.getConnection().waitForServerboundPackets();
			world.getServer().waitFor(server -> !Rules.Of(server.overworld()).IsEnabled(Feature.VERTICAL_SLABS));
			world.getServer().waitFor(server -> NormalMode.IsActive(server.getPlayerList().getPlayers().getFirst()));
			ClickSwitch(context, "wellplaced.settings.normal");
			ClickSwitch(context, "wellplaced.settings.blocked", 0);
			SetText(context, "minecraft:candle\nmy mod");
			ClientSteps.Shoot(context, "settings-3-blocked-mistake");
			SetText(context, "minecraft:candle\n#minecraft:wool\nsomemod:*");
			ClientSteps.Shoot(context, "settings-4-blocked");
			context.clickScreenButton("gui.done");
			world.getServer().waitFor(server -> Rules.Of(server.overworld()).blocked().entries().size() == 3);
			ClientSteps.Check(context, "The file was not written", () -> ReadFile().blocked().entries().equals(List.of("minecraft:candle", "#minecraft:wool", "somemod:*")));
			context.runOnClient(minecraft -> minecraft.gui.setScreen(null));
		}
	}

	/** A server shows only what it allows. */
	private static void ShowServer(ClientGameTestContext context) {
		try (TestDedicatedServerContext server = context.worldBuilder().createServer()) {
			server.runCommand("gamerule wellplaced:vertical_slabs false");
			try (TestDedicatedServerConnection connection = server.connect()) {
				connection.waitForChunksRender();
				Open(context);
				ClientSteps.Shoot(context, "settings-5-server");
				boolean isHidden = context.computeOnClient(minecraft -> !Has(minecraft, SLABS) && Has(minecraft, FENCES));
				if (!isHidden) {
					throw new AssertionError("The settings do not follow the server");
				}

				context.runOnClient(minecraft -> minecraft.gui.setScreen(null));
				server.runCommand("gamerule wellplaced:vertical_slabs true");
				ClientSteps.Check(context, "The client missed a change", () -> Rules.Of(ClientSteps.ClientLevel()).IsEnabled(Feature.VERTICAL_SLABS));
			}
		}
	}

	private static void Open(ClientGameTestContext context) {
		context.setScreen(() -> new SettingsScreen(null));
		context.waitTicks(3);
	}

	/** Presses the button whose text starts with the translation. */
	private static void ClickSwitch(ClientGameTestContext context, String key, Object... arguments) {
		context.runOnClient(minecraft -> {
			String text = Component.translatable(key, arguments).getString();
			AbstractButton button = Widgets(minecraft).filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
				.filter(widget -> widget.getMessage().getString().startsWith(text))
				.findFirst().orElseThrow(() -> new AssertionError("Missing button: " + text));
			button.onPress(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false));
		});
		context.waitTicks(2);
	}

	private static void SetText(ClientGameTestContext context, String text) {
		context.runOnClient(minecraft -> Widgets(minecraft).filter(MultiLineEditBox.class::isInstance).map(MultiLineEditBox.class::cast)
			.findFirst().orElseThrow().setValue(text));
		context.waitTicks(2);
	}

	private static boolean Has(Minecraft minecraft, String key) {
		String text = Component.translatable(key).getString();
		return Widgets(minecraft).anyMatch(widget -> widget.getMessage().getString().startsWith(text));
	}

	private static Stream<AbstractWidget> Widgets(Minecraft minecraft) {
		return minecraft.gui.screen().children().stream().flatMap(SettingsClientTest::Flatten);
	}

	/** Returns the widget and everything inside. */
	private static Stream<AbstractWidget> Flatten(GuiEventListener listener) {
		Stream<AbstractWidget> self = listener instanceof AbstractWidget widget ? Stream.of(widget) : Stream.empty();
		return listener instanceof ContainerEventHandler container
			? Stream.concat(self, container.children().stream().flatMap(SettingsClientTest::Flatten))
			: self;
	}

	private static RuleSet ReadFile() {
		try {
			return Rules.ReadSettings();
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}
}
