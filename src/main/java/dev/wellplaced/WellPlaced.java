package dev.wellplaced;

import com.mojang.logging.LogUtils;
import dev.wellplaced.net.CellUpdatePayload;
import dev.wellplaced.net.NormalModePayload;
import dev.wellplaced.net.RulesPayload;
import dev.wellplaced.net.TargetPartPayload;
import dev.wellplaced.net.VerticalModePayload;
import dev.wellplaced.part.PartStorage;
import dev.wellplaced.rules.NormalMode;
import dev.wellplaced.rules.Rules;
import dev.wellplaced.slab.VerticalMode;
import dev.wellplaced.slab.VerticalSlabs;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;

/** Common entry point. */
public final class WellPlaced implements ModInitializer {
	public static final String MOD_ID = "wellplaced";
	public static final Logger LOGGER = LogUtils.getLogger();

	/** Returns an id in the namespace of the mod. */
	public static Identifier Id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		VerticalSlabs.Register();
		VerticalMode.Register();
		VerticalModePayload.Register();
		NormalMode.Register();
		NormalModePayload.Register();
		PartStorage.Register();
		CellUpdatePayload.Register();
		RulesPayload.Register();
		TargetPartPayload.Register();
		Rules.Register();
	}
}
