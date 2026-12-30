package dev.wellplaced.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.wellplaced.net.VerticalModePayload;
import dev.wellplaced.rules.Feature;
import dev.wellplaced.rules.Rules;
import dev.wellplaced.slab.VerticalMode;
import dev.wellplaced.slab.VerticalSlabs;
import dev.wellplaced.WellPlaced;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;

/** The key that switches between lying and upright slabs. */
final class VerticalKey {
	static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(WellPlaced.Id("wellplaced"));
	private static final KeyMapping KEY = new KeyMapping("key.wellplaced.vertical", InputConstants.KEY_V, CATEGORY);

	private VerticalKey() {
	}

	/** Registers the key and watches it. */
	static void Register() {
		KeyMappingHelper.registerKeyMapping(KEY);
		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
			while (KEY.consumeClick()) {
				Toggle(minecraft);
			}
		});
	}

	/** Switches the mode if the player holds a slab and the server allows it. */
	private static void Toggle(Minecraft minecraft) {
		LocalPlayer player = minecraft.player;
		boolean isAllowed = player != null
			&& Rules.Of(player.level()).IsEnabled(Feature.VERTICAL_SLABS)
			&& (HoldsSlab(player, InteractionHand.MAIN_HAND) || HoldsSlab(player, InteractionHand.OFF_HAND));
		if (!isAllowed || !ClientPlayNetworking.canSend(VerticalModePayload.TYPE)) {
			return;
		}

		boolean isActive = !VerticalMode.IsActive(player);
		VerticalMode.Set(player, isActive);
		ClientPlayNetworking.send(new VerticalModePayload(isActive));
		player.sendOverlayMessage(Component.translatable(isActive ? "wellplaced.slabs.upright" : "wellplaced.slabs.lying"));
	}

	/** Whether the player holds a slab that can stand upright. */
	private static boolean HoldsSlab(LocalPlayer player, InteractionHand hand) {
		return player.getItemInHand(hand).getItem() instanceof BlockItem item && VerticalSlabs.FormOf(item.getBlock()) != null;
	}
}
