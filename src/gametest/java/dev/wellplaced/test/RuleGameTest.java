package dev.wellplaced.test;

import com.google.gson.JsonParser;
import dev.wellplaced.part.PartStorage;
import dev.wellplaced.rules.BlockFilter;
import dev.wellplaced.rules.Feature;
import dev.wellplaced.rules.NormalMode;
import dev.wellplaced.rules.RuleFile;
import dev.wellplaced.rules.Rules;
import dev.wellplaced.rules.RuleSet;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Covers the settings file, the list of blocked blocks, and the game rules. */
public class RuleGameTest {
	private static final BlockPos STAIR = new BlockPos(3, 1, 3);
	private static final Path SETTINGS = FabricLoader.getInstance().getConfigDir().resolve("wellplaced.json");

	@GameTest
	public void missingFileIsCreatedWithDefaults(GameTestHelper helper) throws IOException {
		Path path = TemporaryFile(null);
		helper.assertValueEqual(new RuleFile(path).Load(), RuleSet.DEFAULT, "default rules");
		helper.assertTrue(Files.exists(path), "The file was not created");
		for (Feature feature : Feature.values()) {
			helper.assertTrue(JsonParser.parseString(Files.readString(path)).getAsJsonObject().get(feature.Key()).getAsBoolean(), feature.Key());
		}

		helper.succeed();
	}

	@GameTest
	public void savedRulesAreReadAgain(GameTestHelper helper) throws IOException {
		Path path = TemporaryFile(null);
		RuleSet rules = new RuleSet(Set.of(Feature.SMALL_BLOCKS), new BlockFilter(List.of("minecraft:candle", "#minecraft:flowers", "other:*")));
		RuleFile file = new RuleFile(path);
		file.Load();
		helper.assertTrue(file.Save(rules), "Not saved");
		helper.assertValueEqual(new RuleFile(path).Load(), rules, "loaded rules");
		helper.succeed();
	}

	@GameTest
	public void missingEntriesUseTheDefault(GameTestHelper helper) throws IOException {
		Path path = TemporaryFile("{\"small_blocks\": false}");
		helper.assertValueEqual(new RuleFile(path).Load(), RuleSet.DEFAULT.With(Feature.SMALL_BLOCKS, false), "rules");
		helper.succeed();
	}

	@GameTest
	public void brokenFileIsReportedAndNeverOverwritten(GameTestHelper helper) throws IOException {
		for (String content : List.of("{\"small_blocks\": fal", "[]", "", "{\"small_blocks\": \"maybe\"}", "{\"blocked_blocks\": [\"Not An Id\"]}")) {
			Path path = TemporaryFile(content);
			RuleFile file = new RuleFile(path);
			boolean isReported = false;
			try {
				file.Load();
			} catch (IOException e) {
				isReported = true;
			}

			helper.assertTrue(isReported, "Not reported: " + content);
			helper.assertTrue(!file.Save(RuleSet.DEFAULT), "Saved over: " + content);
			helper.assertValueEqual(Files.readString(path), content, "content of the broken file");
			Files.writeString(path, "{}");
			file.Load();
			helper.assertTrue(file.Save(RuleSet.NOTHING), "A repaired file cannot be saved");
		}

		helper.succeed();
	}

	@GameTest
	public void filterMatchesBlocksModsAndTags(GameTestHelper helper) {
		BlockFilter filter = new BlockFilter(List.of("minecraft:candle", "#minecraft:flower_pots", "other:*"));
		helper.assertTrue(filter.Matches(Blocks.CANDLE.defaultBlockState()), "Block does not match");
		helper.assertTrue(filter.Matches(Blocks.FLOWER_POT.defaultBlockState()), "Tag does not match");
		helper.assertTrue(!filter.Matches(Blocks.TORCH.defaultBlockState()), "Other block matches");
		helper.assertTrue(new BlockFilter(List.of("minecraft:*")).Matches(Blocks.TORCH.defaultBlockState()), "Mod does not match");
		helper.assertTrue(!BlockFilter.EMPTY.Matches(Blocks.TORCH.defaultBlockState()), "Empty filter matches");
		helper.succeed();
	}

	@GameTest(environment = "wellplaced-test:rules")
	public void gameRuleStopsPlacingAndKeepsWhatIsBuilt(GameTestHelper helper) throws IOException {
		ServerPlayer player = TestPlayers.Create(helper);
		player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(STAIR.south(2))));
		helper.setBlock(STAIR, Blocks.OAK_STAIRS);
		helper.assertTrue(PlaceCandle(helper, player, 0.25), "First candle was rejected");
		try {
			SetRule(helper, Feature.SMALL_BLOCKS, false);
			helper.assertTrue(!Rules.Of(helper.getLevel()).IsEnabled(Feature.SMALL_BLOCKS), "The game rule has no effect");
			helper.assertTrue(!PlaceCandle(helper, player, 0.75), "A second candle was placed although small blocks are off");
			helper.assertValueEqual(Count(helper), 1, "candles while the rule is off");
			helper.assertTrue(
				!JsonParser.parseString(Files.readString(SETTINGS)).getAsJsonObject().get("small_blocks").getAsBoolean(), "The file was not updated"
			);
		} finally {
			SetRule(helper, Feature.SMALL_BLOCKS, true);
		}

		helper.assertTrue(PlaceCandle(helper, player, 0.75), "The rule stays off");
		helper.setBlock(STAIR.east(), Blocks.OAK_STAIRS);
		try {
			SetRule(helper, Feature.STAIR_SEATING, false);
			helper.assertTrue(!PlaceCandle(helper, player, 1.5), "A candle was placed on a stair although stair seating is off");
		} finally {
			SetRule(helper, Feature.STAIR_SEATING, true);
		}

		helper.succeed();
	}

	@GameTest(environment = "wellplaced-test:reload", maxTicks = 400)
	public void reloadReadsTheFileAgain(GameTestHelper helper) throws IOException {
		MinecraftServer server = helper.getLevel().getServer();
		RuleFile file = new RuleFile(SETTINGS);
		file.Load();
		file.Save(new RuleSet(RuleSet.DEFAULT.With(Feature.FENCE_ROWS, false).enabled(), new BlockFilter(List.of("#minecraft:candles"))));
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "reload");
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(!Rules.Of(helper.getLevel()).IsEnabled(Feature.FENCE_ROWS), "The file was not read"))
			.thenExecute(() -> {
				helper.assertTrue(!GameRule(server, Feature.FENCE_ROWS), "The game rule differs from the file");
				ServerPlayer player = TestPlayers.Create(helper);
				player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(STAIR.south(2))));
				helper.setBlock(STAIR, Blocks.OAK_STAIRS);
				helper.assertTrue(!PlaceCandle(helper, player, 0.25), "A blocked block was placed");
				Write("{ broken");
				server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "reload");
			})
			.thenIdle(100)
			.thenExecute(() -> {
				helper.assertTrue(!Rules.Of(helper.getLevel()).IsEnabled(Feature.FENCE_ROWS), "A broken file changed the rules");
				SetRule(helper, Feature.SLAB_SEATING, false);
				SetRule(helper, Feature.SLAB_SEATING, true);
				helper.assertValueEqual(Read(), "{ broken", "broken file after a game rule change");
				Write("{}");
				server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "reload");
			})
			.thenWaitUntil(() -> helper.assertValueEqual(Rules.Of(helper.getLevel()), RuleSet.DEFAULT, "rules of the repaired file"))
			.thenSucceed();
	}

	@GameTest(environment = "wellplaced-test:rules")
	public void mixedSlabsRuleAlsoCountsForLyingSlabs(GameTestHelper helper) {
		SharedSpace space = new SharedSpace(helper);
		Vec3 top = new Vec3(0.5, 0.5, 0.5);
		for (boolean isSneaking : new boolean[] {false, true}) {
			space.Player().setShiftKeyDown(isSneaking);
			for (boolean isEnabled : new boolean[] {true, false}) {
				space.Clear(STAIR);
				space.Clear(STAIR.above());
				helper.setBlock(STAIR, Blocks.STONE_SLAB);
				space.Hold(Items.OAK_SLAB, 1);
				try {
					SetRule(helper, Feature.MIXED_SLABS, isEnabled);
					space.ClickAt(STAIR, Direction.UP, top);
				} finally {
					SetRule(helper, Feature.MIXED_SLABS, true);
				}

				helper.assertValueEqual(space.IsPart(STAIR, Blocks.OAK_SLAB), isEnabled, "mixed slab while the rule is " + isEnabled);
				space.AssertHeight(STAIR.above(), 0);
			}
		}

		helper.succeed();
	}

	@GameTest(environment = "wellplaced-test:rules")
	public void everySwitchStopsItsFunction(GameTestHelper helper) {
		SwitchScene scene = new SwitchScene(helper);
		for (Feature feature : Feature.values()) {
			helper.assertTrue(scene.IsActive(feature), feature + " does not work");
			try {
				SetRule(helper, feature, false);
				helper.assertFalse(scene.IsActive(feature), feature + " still works after it was switched off");
			} finally {
				SetRule(helper, feature, true);
			}

			NormalMode.Set(scene.Player(), true);
			helper.assertFalse(scene.IsActive(feature), feature + " still works for a player who places normally");
			NormalMode.Set(scene.Player(), false);
		}

		helper.succeed();
	}

	private static void SetRule(GameTestHelper helper, Feature feature, boolean isEnabled) {
		MinecraftServer server = helper.getLevel().getServer();
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "gamerule wellplaced:" + feature.Key() + " " + isEnabled);
	}

	private static boolean GameRule(MinecraftServer server, Feature feature) {
		return server.getGameRules().availableRules()
			.filter(rule -> rule.getIdentifier().toString().equals("wellplaced:" + feature.Key()))
			.map(rule -> (Boolean) server.getGameRules().get(rule))
			.findFirst().orElseThrow();
	}

	/** Clicks on the step of the stair. An x above 1 reaches the next stair. */
	private static boolean PlaceCandle(GameTestHelper helper, ServerPlayer player, double x) {
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.CANDLE));
		BlockPos pos = helper.absolutePos(STAIR).east((int) x);
		BlockHitResult hit = new BlockHitResult(Vec3.atLowerCornerOf(helper.absolutePos(STAIR)).add(x, 0.5, 0.75), Direction.UP, pos, false);
		InteractionResult result = player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
		return result.consumesAction() && !PartStorage.Cell(helper.getLevel(), pos).IsEmpty();
	}

	private static int Count(GameTestHelper helper) {
		return PartStorage.Cell(helper.getLevel(), helper.absolutePos(STAIR)).Parts().size();
	}

	private static Path TemporaryFile(String content) throws IOException {
		Path path = Files.createTempDirectory("wellplaced").resolve("wellplaced.json");
		return content == null ? path : Files.writeString(path, content);
	}

	private static void Write(String content) {
		try {
			Files.writeString(SETTINGS, content);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	private static String Read() {
		try {
			return Files.readString(SETTINGS);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}
}
