package dev.wellplaced.test;

import dev.wellplaced.part.Octants;
import dev.wellplaced.part.SmallBlocks;
import dev.wellplaced.slab.VerticalSlabBlock;
import dev.wellplaced.slab.VerticalSlabs;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Checks the blocks of all installed mods. */
public final class AllModsGameTest {
	private static final Logger LOGGER = LoggerFactory.getLogger(AllModsGameTest.class);

	@GameTest
	public void everySlabCanStandUpright(GameTestHelper helper) {
		List<Block> slabs = BuiltInRegistries.BLOCK.stream().filter(SlabBlock.class::isInstance).toList();
		for (Block slab : slabs) {
			VerticalSlabBlock form = VerticalSlabs.FormOf(slab);
			helper.assertTrue(form != null, "No upright form of " + slab);
			for (BlockState state : form.getStateDefinition().getPossibleStates()) {
				int octants = Integer.bitCount(Octants.Filled(SmallBlocks.Outline(state)));
				helper.assertValueEqual(octants, Octants.COUNT / 2, "octants of " + state);
			}
		}

		LOGGER.info("Upright forms: {} {}", slabs.size(), CountByMod(slabs));
		helper.succeed();
	}

	/** Measuring a block must not fail, and the list shows whether the rule fits the blocks of all mods. */
	@GameTest
	public void everyBlockCanBeMeasured(GameTestHelper helper) {
		List<Block> small = BuiltInRegistries.BLOCK.stream()
			.filter(block -> block.getStateDefinition().getPossibleStates().stream().mapToInt(SmallBlocks::Slots).max().orElse(0) > 0)
			.toList();
		Map<String, List<String>> names = small.stream().map(BuiltInRegistries.BLOCK::getKey)
			.collect(Collectors.groupingBy(id -> id.getNamespace(), TreeMap::new, Collectors.mapping(id -> id.getPath(), Collectors.toList())));
		names.forEach((mod, blocks) -> LOGGER.info("Small blocks of {} ({}): {}", mod, blocks.size(), String.join(", ", blocks)));
		helper.assertTrue(names.containsKey("minecraft"), "No small blocks");
		helper.succeed();
	}

	private static Map<String, Long> CountByMod(List<Block> blocks) {
		return blocks.stream().collect(Collectors.groupingBy(block -> BuiltInRegistries.BLOCK.getKey(block).getNamespace(), TreeMap::new, Collectors.counting()));
	}
}
