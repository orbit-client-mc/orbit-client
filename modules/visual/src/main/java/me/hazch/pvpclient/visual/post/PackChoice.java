package me.hazch.pvpclient.visual.post;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import me.hazch.pvpclient.visual.shaderpack.source.PackDiscovery;
import me.hazch.pvpclient.visual.shaderpack.source.PackText;
import me.hazch.pvpclient.visual.terrain.BlockIdTable;
import me.hazch.pvpclient.visual.terrain.PackTerrain;
import net.minecraft.client.Minecraft;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Which shader pack is chosen. At start-up it is the one in the Java option {@code -Dpvpclient.shaderpack=<name>} or, without it, the
 * one saved the last time ({@link PackChoiceFile}); afterwards the screen changes it. The name is that of a folder or {@code .zip} in
 * the game's {@code shaderpacks} folder; null is "no pack". Render thread only, like everything that reads it.
 */
final class PackChoice {

	static final String PROPERTY = "pvpclient.shaderpack";
	private static final String FOLDER = "shaderpacks";
	private static final int MAX_PROBLEM = 300;
	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Visual");

	private static String chosen;
	private static String problem;
	private static boolean startupRead;
	private static PackChoiceFile file;

	private PackChoice() {
	}

	/** Reads the Java option and the saved choice, once. Needs the game folder, so it waits for the first thing that has the game. */
	static void ensureStartup(Minecraft minecraft) {
		if (startupRead) {
			return;
		}
		startupRead = true;
		file = new PackChoiceFile(minecraft.gameDir.toPath());
		chosen = PackChoiceFile.startupChoice(System.getProperty(PROPERTY), file.read());
		PackTerrain.setPackMeshes(chosen != null);
		if (chosen != null) {
			LOGGER.info("Shader pack chosen at start-up: '{}'", chosen);
		} else {
			// Nothing will publish ids: without this the mesher would keep counting blocks as "meshed before the ids were ready".
			BlockIdTable.clear();
		}
	}

	/** Whether the Java option names a pack: at start-up it wins over the saved choice, so a choice made on the screen is not kept. */
	static boolean javaOptionPresent() {
		return PackChoiceFile.validName(System.getProperty(PROPERTY)).isPresent();
	}

	/** The chosen pack, null for none. It may be one that failed: see {@link #problem()}. */
	static String chosen() {
		return chosen;
	}

	/** What went wrong with the chosen pack, worded for the screen, or null. */
	static String problem() {
		return problem;
	}

	/** Chooses {@code name} (null for none) and forgets the problem of the one before. Does not save: see {@link #remember}. */
	static void choose(String name) {
		chosen = PackChoiceFile.validName(name).orElse(null);
		problem = null;
	}

	/**
	 * The chosen pack could not be used. Said for the screen, and, if it is the one saved, forgotten for the next session: a pack that
	 * fails is not remembered, whether it failed while being read at start-up or after the player applied it.
	 */
	static void reportProblem(Throwable cause) {
		String message = cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
		problem = PackText.clean(message, MAX_PROBLEM);
		if (file != null && chosen != null && file.read().filter(chosen::equals).isPresent()) {
			remember(null);
		}
	}

	/** Keeps {@code name} (null for none) for the next session. A file that cannot be written is said in the log; the game goes on. */
	static void remember(String name) {
		if (file == null) {
			return;
		}
		try {
			file.write(name);
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Could not save the shader pack choice; it will not be remembered next time", e);
		}
	}

	static Path folder(Minecraft minecraft) {
		return minecraft.gameDir.toPath().resolve(FOLDER);
	}

	/** The packs in the {@code shaderpacks} folder, by name, in the order of the list. Empty, with a line in the log, if it cannot be read. */
	static List<String> available(Minecraft minecraft) {
		try {
			return PackDiscovery.list(folder(minecraft)).stream().map(PackDiscovery.Entry::name).toList();
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Could not list the shader packs", e);
			return List.of();
		}
	}
}
