package dev.wellplaced.client;

import dev.wellplaced.rules.BlockFilter;
import dev.wellplaced.rules.RuleSet;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Edits the blocks that the mod leaves alone, one entry per line. */
final class BlockedBlocksScreen extends Screen {
	private static final int WIDTH = 310;
	private static final int BUTTON_WIDTH = 150;
	private static final int SPACING = 6;
	/** The space for the two lines of text and the distances. */
	private static final int TEXT_HEIGHT = 44;

	private final SettingsScreen m_parent;
	private final RuleSet m_rules;
	private final HeaderAndFooterLayout m_layout = new HeaderAndFooterLayout(this);
	private String m_text;
	private @Nullable StringWidget m_message;
	private @Nullable Button m_done;

	/** Creates the screen with the current entries. */
	BlockedBlocksScreen(SettingsScreen parent, RuleSet rules) {
		super(Component.translatable("wellplaced.settings.blocked.title"));
		this.m_parent = parent;
		this.m_rules = rules;
		this.m_text = String.join("\n", rules.blocked().entries());
	}

	@Override
	protected void init() {
		this.m_layout.removeChildren();
		LinearLayout content = LinearLayout.vertical().spacing(SPACING);
		content.addChild(new StringWidget(Component.translatable("wellplaced.settings.blocked.description"), this.font).setMaxWidth(WIDTH));
		MultiLineEditBox box = MultiLineEditBox.builder()
			.setPlaceholder(Component.literal("minecraft:candle"))
			.build(this.font, WIDTH, Math.max(BUTTON_WIDTH / 2, this.m_layout.getContentHeight() - TEXT_HEIGHT), this.title);
		box.setValue(this.m_text);
		box.setValueListener(this::OnTextChanged);
		content.addChild(box);
		this.m_message = content.addChild(new StringWidget(WIDTH, this.font.lineHeight, Component.empty(), this.font));
		this.m_layout.addTitleHeader(this.title, this.font);
		this.m_layout.addToContents(content);
		LinearLayout footer = this.m_layout.addToFooter(LinearLayout.horizontal().spacing(SPACING));
		this.m_done = footer.addChild(Button.builder(CommonComponents.GUI_DONE, button -> this.Save()).width(BUTTON_WIDTH).build());
		footer.addChild(Button.builder(CommonComponents.GUI_CANCEL, button -> this.onClose()).width(BUTTON_WIDTH).build());
		this.m_layout.visitWidgets(this::addRenderableWidget);
		this.OnTextChanged(this.m_text);
		this.m_layout.arrangeElements();
	}

	@Override
	protected void repositionElements() {
		this.rebuildWidgets();
	}

	@Override
	public void onClose() {
		this.m_parent.Reopen();
	}

	/** Shows the first mistake, which has to be repaired before saving. */
	private void OnTextChanged(String text) {
		this.m_text = text;
		Optional<String> invalid = this.Filter().FindInvalidEntry();
		if (this.m_message != null && this.m_done != null) {
			Component message = invalid.<Component>map(entry -> Component.translatable("wellplaced.settings.blocked.invalid", entry).withStyle(ChatFormatting.RED))
				.orElse(Component.empty());
			this.m_message.setMessage(message);
			this.m_done.active = invalid.isEmpty();
		}
	}

	/** Returns the entries of the text box. */
	private BlockFilter Filter() {
		List<String> entries = this.m_text.lines().map(String::strip).filter(line -> !line.isEmpty()).distinct().toList();
		return new BlockFilter(entries);
	}

	/** Applies the entries and returns to the settings. */
	private void Save() {
		this.m_parent.Apply(new RuleSet(this.m_rules.enabled(), this.Filter()));
		this.onClose();
	}
}
