package dev.wellplaced.client;

import dev.wellplaced.net.NormalModePayload;
import dev.wellplaced.rules.Feature;
import dev.wellplaced.rules.NormalMode;
import dev.wellplaced.rules.RuleSet;
import dev.wellplaced.rules.Rules;
import dev.wellplaced.WellPlaced;
import java.io.IOException;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** The settings of the mod. On a server, players only see the functions that are enabled there, and cannot change them. */
public final class SettingsScreen extends Screen {
	private static final int WIDTH = 310;
	private static final int BUTTON_HEIGHT = 20;
	private static final int SPACING = 4;

	private final @Nullable Screen m_parent;
	private final HeaderAndFooterLayout m_layout = new HeaderAndFooterLayout(this);
	private @Nullable ScrollableLayout m_list;
	private RuleSet m_rules = RuleSet.NOTHING;
	private boolean m_isBroken;

	/** Creates the screen. Closing it returns to the parent. */
	public SettingsScreen(@Nullable Screen parent) {
		super(Component.translatable("wellplaced.settings.title"));
		this.m_parent = parent;
	}

	@Override
	protected void init() {
		this.LoadRules();
		this.m_layout.removeChildren();
		LinearLayout content = LinearLayout.vertical().spacing(SPACING);
		this.AddPersonal(content);
		if (this.CanEdit()) {
			this.AddSwitches(content);
		} else {
			this.AddEnabledFunctions(content);
		}

		this.m_layout.addTitleHeader(this.title, this.font);
		this.m_list = this.m_layout.addToContents(new ScrollableLayout(this.minecraft, content, this.m_layout.getContentHeight()));
		this.m_layout.addToFooter(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose()).width(200).build());
		this.m_layout.visitWidgets(this::addRenderableWidget);
		this.repositionElements();
	}

	@Override
	protected void repositionElements() {
		if (this.m_list != null) {
			this.m_list.arrangeElements();
			this.m_list.setMaxHeight(this.m_layout.getContentHeight());
		}

		this.m_layout.arrangeElements();
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(this.m_parent);
	}

	/** Whether the player owns the world. Without a world, the settings file can be changed. */
	private boolean CanEdit() {
		return this.minecraft.level == null || this.minecraft.hasSingleplayerServer();
	}

	/** Reads the rules of the world, or the settings file if there is no world. */
	private void LoadRules() {
		this.m_isBroken = false;
		if (this.minecraft.level != null) {
			this.m_rules = Rules.Of(this.minecraft.level);
			return;
		}

		try {
			this.m_rules = Rules.ReadSettings();
		} catch (IOException e) {
			WellPlaced.LOGGER.error("Cannot show the settings", e);
			this.m_isBroken = true;
		}
	}

	/** Shows the screen again with the current rules. */
	void Reopen() {
		this.minecraft.gui.setScreen(new SettingsScreen(this.m_parent));
	}

	/** Stores new rules in the world or in the settings file. */
	void Apply(RuleSet rules) {
		this.m_rules = rules;
		IntegratedServer server = this.minecraft.getSingleplayerServer();
		if (server == null) {
			Rules.WriteSettings(rules);
		} else {
			// The game waits for no packet here, so show the new rules at once.
			Rules.SetClientRules(rules);
			server.execute(() -> Rules.Change(server, rules));
		}
	}

	/** Adds the setting that only matters for the player. */
	private void AddPersonal(LinearLayout content) {
		if (this.minecraft.player == null || !ClientPlayNetworking.canSend(NormalModePayload.TYPE)) {
			return;
		}

		this.AddHeading(content, "wellplaced.settings.personal");
		content.addChild(CycleButton.onOffBuilder(NormalMode.IsActive(this.minecraft.player))
			.withTooltip(isActive -> Tooltip.create(Component.translatable("wellplaced.settings.normal.description")))
			.create(0, 0, WIDTH, BUTTON_HEIGHT, Component.translatable("wellplaced.settings.normal"), (button, isActive) -> this.SetNormalMode(isActive)));
	}

	/** Switches the mod on or off for what the player places. */
	private void SetNormalMode(boolean isActive) {
		if (this.minecraft.player != null) {
			NormalMode.Set(this.minecraft.player, isActive);
			ClientPlayNetworking.send(new NormalModePayload(isActive));
		}
	}

	/** Adds a switch for every function and the button for blocked blocks. */
	private void AddSwitches(LinearLayout content) {
		this.AddHeading(content, "wellplaced.settings.functions");
		if (this.m_isBroken) {
			this.AddText(content, Component.translatable("wellplaced.settings.unreadable").withStyle(ChatFormatting.RED));
			return;
		}

		for (Feature feature : Feature.values()) {
			content.addChild(CycleButton.onOffBuilder(this.m_rules.IsEnabled(feature))
				.create(0, 0, WIDTH, BUTTON_HEIGHT, NameOf(feature), (button, isEnabled) -> this.Apply(this.m_rules.With(feature, isEnabled))));
		}

		Component blocked = Component.translatable("wellplaced.settings.blocked", this.m_rules.blocked().entries().size());
		content.addChild(Button.builder(blocked, button -> this.minecraft.gui.setScreen(new BlockedBlocksScreen(this, this.m_rules))).width(WIDTH).build());
	}

	/** Lists what the server allows. */
	private void AddEnabledFunctions(LinearLayout content) {
		boolean isEmpty = Stream.of(Feature.values()).noneMatch(this.m_rules::IsEnabled);
		this.AddHeading(content, isEmpty ? "wellplaced.settings.server.nothing" : "wellplaced.settings.server");
		Stream.of(Feature.values()).filter(this.m_rules::IsEnabled).forEach(feature -> this.AddText(content, NameOf(feature)));
	}

	/** Adds the heading of a group. */
	private void AddHeading(LinearLayout content, String key) {
		content.addChild(
			new StringWidget(Component.translatable(key).withStyle(ChatFormatting.YELLOW), this.font).setMaxWidth(WIDTH), settings -> settings.paddingTop(SPACING)
		);
	}

	/** Adds a line of text. */
	private void AddText(LinearLayout content, Component text) {
		content.addChild(new StringWidget(text, this.font).setMaxWidth(WIDTH));
	}

	/** Returns the name of a function, which is the same as the one of its game rule. */
	private static Component NameOf(Feature feature) {
		return Component.translatable("gamerule.wellplaced." + feature.Key());
	}
}
