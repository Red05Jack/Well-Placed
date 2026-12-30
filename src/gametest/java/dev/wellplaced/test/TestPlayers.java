package dev.wellplaced.test;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.level.GameType;

/** Creates players for tests. Mods such as Towny need different names and a connection for their answers. */
final class TestPlayers {
	static final boolean HAS_TOWNY = FabricLoader.getInstance().isModLoaded("towny");
	private static final AtomicInteger COUNT = new AtomicInteger();

	private TestPlayers() {
	}

	/** Returns a new player in survival mode who is not in the level. */
	static ServerPlayer Create(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		GameProfile profile = new GameProfile(UUID.randomUUID(), "Tester" + COUNT.incrementAndGet());
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
		ServerPlayer player = new ServerPlayer(server, helper.getLevel(), profile, cookie.clientInformation()) {
			@Override
			public GameType gameMode() {
				return GameType.SURVIVAL;
			}

			@Override
			public boolean isClientAuthoritative() {
				return false;
			}
		};
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		player.connection = new ServerGamePacketListenerImpl(server, connection, player, cookie);
		GameType.SURVIVAL.updatePlayerAbilities(player.getAbilities());
		if (HAS_TOWNY) {
			// Towny only lets known players and operators build.
			server.getPlayerList().op(player.nameAndId(), Optional.of(LevelBasedPermissionSet.OWNER), Optional.empty());
		}

		return player;
	}

	/** Returns a name that no earlier run has used, because the world of the tests stays. */
	static String UniqueName(String prefix) {
		return prefix + Long.toString(System.currentTimeMillis(), Character.MAX_RADIX) + COUNT.incrementAndGet();
	}

	/** Lets a new player without special rights join the level. */
	static ServerPlayer Join(GameTestHelper helper, BlockPos pos) {
		ServerLevel level = helper.getLevel();
		String name = UniqueName("G");
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUIDUtil.createOfflinePlayerUUID(name), name), false);
		ServerPlayer player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
		player.setGameMode(GameType.SURVIVAL);
		BlockPos absolute = helper.absolutePos(pos);
		player.teleportTo(absolute.getX() + 0.5, absolute.getY(), absolute.getZ() + 0.5);
		return player;
	}
}
