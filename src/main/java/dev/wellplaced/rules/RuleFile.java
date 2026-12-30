package dev.wellplaced.rules;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import dev.wellplaced.WellPlaced;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.GsonHelper;

/** Reads and writes the settings file. A file that cannot be read is never overwritten, so typing errors do not destroy settings. */
public final class RuleFile {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final String BLOCKED_BLOCKS = "blocked_blocks";

	private final Path m_path;
	private boolean m_isBroken;

	/** Creates the access to the file, which does not have to exist. */
	public RuleFile(Path path) {
		this.m_path = path;
	}

	/** Reads the file and creates it if it is missing. */
	public RuleSet Load() throws IOException {
		this.m_isBroken = false;
		if (Files.notExists(this.m_path)) {
			this.Save(RuleSet.DEFAULT);
			return RuleSet.DEFAULT;
		}

		try {
			return Parse(JsonParser.parseString(Files.readString(this.m_path)));
		} catch (IOException | JsonParseException e) {
			this.m_isBroken = true;
			throw new IOException("Cannot read " + this.m_path + ": " + e.getMessage(), e);
		}
	}

	/** Returns whether the rules were written. */
	public boolean Save(RuleSet rules) {
		if (this.m_isBroken) {
			WellPlaced.LOGGER.warn("{} is broken and was not changed. Repair it and run /reload", this.m_path);
			return false;
		}

		JsonObject json = new JsonObject();
		for (Feature feature : Feature.values()) {
			json.addProperty(feature.Key(), rules.IsEnabled(feature));
		}

		JsonArray blocked = new JsonArray();
		rules.blocked().entries().forEach(blocked::add);
		json.add(BLOCKED_BLOCKS, blocked);
		try {
			Files.createDirectories(this.m_path.getParent());
			Path temporary = this.m_path.resolveSibling(this.m_path.getFileName() + ".tmp");
			Files.writeString(temporary, GSON.toJson(json) + "\n");
			Files.move(temporary, this.m_path, StandardCopyOption.REPLACE_EXISTING);
			return true;
		} catch (IOException e) {
			WellPlaced.LOGGER.error("Cannot write {}", this.m_path, e);
			return false;
		}
	}

	/** Reads the rules. Missing entries have their default value. */
	private static RuleSet Parse(JsonElement element) {
		JsonObject json = GsonHelper.convertToJsonObject(element, "settings");
		RuleSet rules = RuleSet.DEFAULT;
		for (Feature feature : Feature.values()) {
			rules = rules.With(feature, ReadSwitch(json, feature.Key()));
		}

		List<String> entries = new ArrayList<>();
		for (JsonElement entry : GsonHelper.getAsJsonArray(json, BLOCKED_BLOCKS, new JsonArray())) {
			entries.add(GsonHelper.convertToString(entry, BLOCKED_BLOCKS));
		}

		BlockFilter blocked = new BlockFilter(entries);
		blocked.FindInvalidEntry().ifPresent(entry -> {
			throw new JsonParseException("\"" + entry + "\" in " + BLOCKED_BLOCKS + " is not a block, a mod, or a tag");
		});
		return new RuleSet(rules.enabled(), blocked);
	}

	/** Gson would silently read any text as false. */
	private static boolean ReadSwitch(JsonObject json, String key) {
		if (!json.has(key)) {
			return true;
		}

		if (!json.get(key).isJsonPrimitive() || !json.getAsJsonPrimitive(key).isBoolean()) {
			throw new JsonParseException(key + " must be true or false");
		}

		return json.get(key).getAsBoolean();
	}
}
