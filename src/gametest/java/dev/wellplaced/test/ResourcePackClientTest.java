package dev.wellplaced.test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.PackRepository;

/** Turns on the resource packs from the folder in WELLPLACED_RESOURCE_PACKS for all following client tests. */
public class ResourcePackClientTest implements FabricClientGameTest {
	private static final int RELOAD_TICKS = 2400;

	@Override
	public void runTest(ClientGameTestContext context) {
		String folder = System.getenv("WELLPLACED_RESOURCE_PACKS");
		if (folder != null && !folder.isEmpty()) {
			context.runOnClient(minecraft -> Select(minecraft, CopyPacks(Path.of(folder), minecraft.getResourcePackDirectory())));
			context.waitTicks(5);
			context.waitFor(minecraft -> minecraft.gui.overlay() == null, RELOAD_TICKS);
		}

		// Some mods show their own window first.
		context.waitTicks(20);
		context.setScreen(TitleScreen::new);
	}

	/** Copies the packs into the game and returns their IDs. */
	private static List<String> CopyPacks(Path source, Path target) {
		try (Stream<Path> files = Files.list(source)) {
			Files.createDirectories(target);
			List<String> ids = new ArrayList<>();
			for (Path file : files.sorted().toList()) {
				Files.copy(file, target.resolve(file.getFileName()), StandardCopyOption.REPLACE_EXISTING);
				ids.add("file/" + file.getFileName());
			}

			return ids;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Adds the packs to the selected ones and reloads the resources. */
	private static void Select(Minecraft minecraft, List<String> ids) {
		PackRepository repository = minecraft.getResourcePackRepository();
		repository.reload();
		List<String> selected = new ArrayList<>(repository.getSelectedIds());
		selected.addAll(ids);
		repository.setSelected(selected);
		if (!repository.getSelectedIds().containsAll(ids)) {
			throw new AssertionError("Not all resource packs are active: " + repository.getSelectedIds());
		}

		minecraft.reloadResourcePacks();
	}
}
