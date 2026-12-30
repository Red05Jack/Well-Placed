package dev.wellplaced.slab;

import com.mojang.serialization.Codec;
import dev.wellplaced.rules.Feature;
import dev.wellplaced.rules.Rules;
import dev.wellplaced.WellPlaced;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.player.Player;

/** Remembers for each player whether slabs are placed upright. */
public final class VerticalMode {
	private static final AttachmentType<Boolean> TYPE = AttachmentRegistry.create(
		WellPlaced.Id("vertical_mode"),
		builder -> builder.persistent(Codec.BOOL).copyOnDeath().syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.targetOnly())
	);

	private VerticalMode() {
	}

	/** Loads this class, which registers the attachment type. */
	public static void Register() {
	}

	/** Whether the player places slabs upright and the server allows it. */
	public static boolean IsActive(Player player) {
		return Rules.Of(player.level()).IsEnabled(Feature.VERTICAL_SLABS) && player.getAttachedOrElse(TYPE, false);
	}

	/** Switches the mode of the player. */
	public static void Set(Player player, boolean isActive) {
		player.setAttached(TYPE, isActive);
	}
}
