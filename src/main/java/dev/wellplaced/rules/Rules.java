package dev.wellplaced.rules;

import dev.wellplaced.WellPlaced;
import dev.wellplaced.net.RulesPayload;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;

/** Keeps the settings file, the game rules, and the clients in step. The file decides when the server starts and on /reload. */
public final class Rules {
	private static final Map<Feature, GameRule<Boolean>> GAME_RULES = new EnumMap<>(Feature.class);
	private static final RuleFile FILE = new RuleFile(FabricLoader.getInstance().getConfigDir().resolve("wellplaced.json"));

	private static volatile RuleSet serverRules = RuleSet.DEFAULT;
	private static volatile RuleSet clientRules = RuleSet.NOTHING;

	private Rules() {
	}

	/** Registers the game rules and reads the file whenever a server starts or reloads. */
	public static void Register() {
		GameRuleCategory category = GameRuleCategory.register(WellPlaced.Id("wellplaced"));
		for (Feature feature : Feature.values()) {
			GameRule<Boolean> gameRule = GameRuleBuilder.forBoolean(true).category(category).buildAndRegister(WellPlaced.Id(feature.Key()));
			GAME_RULES.put(feature, gameRule);
			GameRuleEvents.changeCallback(gameRule).register((isEnabled, server) -> OnGameRuleChanged(server, feature, isEnabled));
		}

		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			serverRules = ReadGameRules(server);
			ReadFile(server);
		});
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, isSuccessful) -> ReadFile(server));
		ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> Send(listener.player));
	}

	/** Returns the rules for the level. A client gets them from its server. Nothing is enabled for a player who wants to place blocks normally. */
	public static RuleSet Of(Level level) {
		if (NormalMode.IsPlacing()) {
			return RuleSet.NOTHING;
		}

		return level.isClientSide() ? clientRules : serverRules;
	}

	/** Changes the rules that the client got from its server. */
	public static void SetClientRules(RuleSet rules) {
		clientRules = rules;
	}

	/** Reads the settings file while no world is open. */
	public static RuleSet ReadSettings() throws IOException {
		return FILE.Load();
	}

	/** Writes the settings file while no world is open. The next world uses it. */
	public static void WriteSettings(RuleSet rules) {
		FILE.Save(rules);
	}

	/** Changes the rules of a running server, its game rules, and the settings file. */
	public static void Change(MinecraftServer server, RuleSet rules) {
		serverRules = rules;
		FILE.Save(rules);
		ShowRules(server);
	}

	/** Makes the game rules and the players follow the rules. */
	private static void ShowRules(MinecraftServer server) {
		GAME_RULES.forEach((feature, gameRule) -> server.getGameRules().set(gameRule, serverRules.IsEnabled(feature), server));
		server.getPlayerList().getPlayers().forEach(Rules::Send);
	}

	/** Returns the game rules of the world. */
	private static RuleSet ReadGameRules(MinecraftServer server) {
		RuleSet rules = RuleSet.DEFAULT;
		for (Feature feature : Feature.values()) {
			rules = rules.With(feature, server.getGameRules().get(GAME_RULES.get(feature)));
		}

		return rules;
	}

	/** Reads the file. If it is broken, everything stays as it is and the operators are told. */
	private static void ReadFile(MinecraftServer server) {
		try {
			serverRules = FILE.Load();
		} catch (IOException e) {
			WellPlaced.LOGGER.error("The settings stay as they are", e);
			Component message = Component.translatable("wellplaced.settings.broken", e.getMessage()).withStyle(ChatFormatting.RED);
			server.getPlayerList().getPlayers().stream()
				.filter(player -> server.getPlayerList().isOp(player.nameAndId()))
				.forEach(player -> player.sendSystemMessage(message));
			return;
		}

		ShowRules(server);
	}

	/** Writes a changed game rule into the file. */
	private static void OnGameRuleChanged(MinecraftServer server, Feature feature, boolean isEnabled) {
		if (serverRules.IsEnabled(feature) != isEnabled) {
			serverRules = serverRules.With(feature, isEnabled);
			FILE.Save(serverRules);
			server.getPlayerList().getPlayers().forEach(Rules::Send);
		}
	}

	/** Sends the rules to a player who has this mod. */
	private static void Send(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, RulesPayload.TYPE)) {
			ServerPlayNetworking.send(player, new RulesPayload(serverRules));
		}
	}
}
