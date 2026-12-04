package me.hazch.pvpclient.visual.post;

import java.io.IOException;
import java.nio.file.Path;
import me.hazch.pvpclient.visual.shaderpack.ShaderPack;
import me.hazch.pvpclient.visual.shaderpack.option.OptionStore;
import me.hazch.pvpclient.visual.shaderpack.option.OptionValues;
import me.hazch.pvpclient.visual.shaderpack.settings.PackSettings;
import me.hazch.pvpclient.visual.shaderpack.source.PackDiscovery;
import me.hazch.pvpclient.visual.shaderpack.source.PackSource;
import net.minecraft.client.Minecraft;

/**
 * Reads and saves the settings of a pack in the {@code shaderpacks} folder, for the settings screen. It does not depend on the pack
 * being the one in use: the pack is opened, read, and closed again before the screen shows (a zip stays locked on Windows while open).
 */
final class PackSettingsFiles {

	private PackSettingsFiles() {
	}

	/**
	 * What can be set in {@code name} and what is saved for it.
	 *
	 * @throws IOException if there is no such pack or it cannot be read; a folder that is not a pack throws a {@link RuntimeException}
	 */
	static PackSettings open(Minecraft minecraft, String name) throws IOException {
		Path folder = PackChoice.folder(minecraft);
		PackDiscovery.Entry entry = PackDiscovery.find(folder, name)
			.orElseThrow(() -> new IOException("No shader pack called '" + name + "' in " + folder));
		PackSource source = PackDiscovery.open(entry);
		ShaderPack pack;
		try {
			pack = ShaderPack.load(source);
		} catch (RuntimeException e) {
			source.close();
			throw e;
		}
		try (pack) {
			OptionValues saved = OptionStore.load(folder, entry.name(), pack.options());
			return PackSettings.read(entry.name(), pack, saved, GlDiagnostics.macros(), minecraft.options.language);
		}
	}

	/**
	 * Writes the values next to the pack. If the pack is the one chosen, it is read again with them (and the terrain meshed again),
	 * which stops the game for a few seconds.
	 *
	 * @return whether the chosen pack was reloaded
	 */
	static boolean save(Minecraft minecraft, PackSettings settings) throws IOException {
		Path folder = PackChoice.folder(minecraft);
		OptionStore.save(folder, settings.packName(), settings.values());
		String chosen = PackChoice.chosen();
		if (chosen == null) {
			return false;
		}
		boolean isChosen = PackDiscovery.find(folder, chosen).map(entry -> entry.name().equals(settings.packName())).orElse(false);
		if (isChosen) {
			PackHost.select(minecraft, chosen);
		}
		return isChosen;
	}
}
