package dev.wellplaced.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.wellplaced.part.PartFocus;
import dev.wellplaced.part.PartTargetHolder;
import net.minecraft.network.protocol.game.ServerboundPickItemFromBlockPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Lets players pick a single part. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {
	@Shadow
	public ServerPlayer player;

	@WrapMethod(method = "handlePickItemFromBlock")
	private void wellplaced$pickPart(ServerboundPickItemFromBlockPacket packet, Operation<Void> original) {
		ServerLevel level = this.player.level();
		if (!level.getServer().isSameThread()) {
			// The packet is handled again on the server thread.
			original.call(packet);
			return;
		}

		int slot = ((PartTargetHolder) this.player.gameMode).wellplaced$targetSlot(packet.pos());
		PartFocus.Run(level, packet.pos(), slot, () -> original.call(packet));
	}
}
