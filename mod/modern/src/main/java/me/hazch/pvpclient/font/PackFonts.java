package me.hazch.pvpclient.font;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.BuiltInPackSource;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Whether a resource pack, the player's or the server's, brings the font in use instead of the game's: whether it
 * changes where the game's Latin letters come from. A pack that only adds to {@code font/default.json} (servers do,
 * for icons) leaves the letters alone and does not count.
 */
final class PackFonts {

	/** The definition of the game's letters, which {@code font/default.json} refers to, and their page. */
	private static final Identifier LETTERS = Identifier.withDefaultNamespace("font/include/default.json");
	private static final Identifier LATIN_PAGE = Identifier.withDefaultNamespace("textures/font/ascii.png");

	private PackFonts() {
	}

	static boolean bringsFont(ResourceManager resources) {
		boolean definesLetters = resources.getResourceStack(LETTERS).stream().anyMatch(PackFonts::isFromPack);
		return definesLetters || resources.getResource(LATIN_PAGE).map(PackFonts::isFromPack).orElse(false);
	}

	private static boolean isFromPack(Resource resource) {
		return !BuiltInPackSource.VANILLA_ID.equals(resource.sourcePackId());
	}
}
