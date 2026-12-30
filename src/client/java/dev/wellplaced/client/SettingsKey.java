package dev.wellplaced.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

/** The key that opens the settings. It is unbound until the player chooses one. */
final class SettingsKey {
	private static final KeyMapping KEY = new KeyMapping("key.wellplaced.settings", InputConstants.UNKNOWN.getValue(), VerticalKey.CATEGORY);

	private SettingsKey() {
	}

	/** Registers the key and watches it. */
	static void Register() {
		KeyMappingHelper.registerKeyMapping(KEY);
		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
			while (KEY.consumeClick()) {
				minecraft.gui.setScreen(new SettingsScreen(null));
			}
		});
	}
}
