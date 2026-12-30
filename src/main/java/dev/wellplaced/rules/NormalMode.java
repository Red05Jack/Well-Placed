package dev.wellplaced.rules;

import com.mojang.serialization.Codec;
import dev.wellplaced.WellPlaced;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/** Remembers for each player whether the mod leaves everything alone that the player places. */
public final class NormalMode {
	private static final AttachmentType<Boolean> TYPE = AttachmentRegistry.create(
		WellPlaced.Id("normal_mode"),
		builder -> builder.persistent(Codec.BOOL).copyOnDeath().syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.targetOnly())
	);
	/** The server and the client of a single player game run in different threads. */
	private static final ThreadLocal<Boolean> IS_PLACING = ThreadLocal.withInitial(() -> false);

	private NormalMode() {
	}

	/** Loads this class, which registers the attachment type. */
	public static void Register() {
	}

	/** Whether the player wants to place blocks as without the mod. */
	public static boolean IsActive(Player player) {
		return player.getAttachedOrElse(TYPE, false);
	}

	/** Switches the mode of the player. */
	public static void Set(Player player, boolean isActive) {
		player.setAttached(TYPE, isActive);
	}

	/** Uses an item. No function of the mod is active meanwhile if the player wants that. */
	public static <T> T Use(@Nullable Player player, Supplier<T> action) {
		if (player == null || !IsActive(player)) {
			return action.get();
		}

		boolean wasPlacing = IS_PLACING.get();
		IS_PLACING.set(true);
		try {
			return action.get();
		} finally {
			IS_PLACING.set(wasPlacing);
		}
	}

	/** Whether a player in this mode uses an item right now. */
	static boolean IsPlacing() {
		return IS_PLACING.get();
	}
}
