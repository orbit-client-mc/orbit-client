package me.hazch.pvpclient.font;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import com.mojang.datafixers.util.Pair;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.providers.GlyphProviderDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Where the chosen font meets the game's {@link FontManager}, through {@code CustomFontManagerMixin}. Every font reload
 * of the game (a resource reload, or one of {@link FontReloads}) reads the font definitions of the resource packs; the
 * chosen font is added to the default font's, after them, so that it comes first and the game's own providers (bitmap,
 * then unifont) draw only what it lacks. Not a resource pack: the player cannot disable or reorder it, and nothing but
 * the font manager sees it.
 *
 * <p>The choice is made on the client thread; a reload starts on whatever thread the game reloads on and reads the
 * definitions on its workers, so everything here is handed over through volatile fields of values never changed.
 */
public final class FontInjection {

	/** {@link #appliedScale()} while no chosen font is in the game. */
	public static final int NOT_APPLIED = 0;
	/** Off while the game's "force Unicode font" is on, which so keeps its meaning. */
	private static final FontOption.Filter NOT_UNIFORM = new FontOption.Filter(Map.of(FontOption.UNIFORM, false));
	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Font");

	private static volatile FontChoice choice;
	/** What the reload under way adds to the default font; null for nothing. */
	private static volatile ChosenFontDefinition pending;
	private static volatile int appliedScale = NOT_APPLIED;
	private static volatile FontManager fontManager;
	private static final AtomicReference<FontChoice> REJECTED = new AtomicReference<>();

	private FontInjection() {
	}

	/** The font the next reload gives the game; null for the game's own. */
	static void choose(FontChoice chosen) {
		choice = chosen;
	}

	/** Forgets {@code rejected} if it is still the choice, so that later reloads, a new GUI scale's too, skip it. */
	static void withdraw(FontChoice rejected) {
		if (choice == rejected) {
			choice = null;
			appliedScale = NOT_APPLIED;
		}
	}

	/** The oversample the chosen font was loaded with by the last reload, or {@link #NOT_APPLIED}. */
	static int appliedScale() {
		return appliedScale;
	}

	/** The game's font manager, once it has loaded its fonts; null before. */
	static FontManager fontManager() {
		return fontManager;
	}

	/** A font the game could not load since the last call, to be dealt with on the client thread. */
	static Optional<FontChoice> takeRejected() {
		return Optional.ofNullable(REJECTED.getAndSet(null));
	}

	static void reject(FontChoice rejected) {
		REJECTED.set(rejected);
	}

	/**
	 * Called as a font reload starts, before any definition is read: decides what it adds. Nothing when a resource pack
	 * brings its own font and the player did not ask to go over it.
	 */
	public static void prepare(FontManager manager, ResourceManager resources) {
		fontManager = manager;
		FontChoice chosen = choice;
		if (chosen == null || !chosen.overridesPack() && PackFonts.bringsFont(resources)) {
			if (chosen != null) {
				LOGGER.info("A resource pack brings its own font; keeping it over {}", chosen.name());
			}
			pending = null;
			appliedScale = NOT_APPLIED;
			return;
		}
		int scale = FontReloads.oversample(Minecraft.getInstance());
		pending = new ChosenFontDefinition(chosen, scale);
		appliedScale = scale;
	}

	/**
	 * Called with the providers read for each font, highest priority last: adds the chosen one to the default font.
	 * The game only logs the entry's id, so the last entry's is reused.
	 */
	public static void addTo(Identifier fontName, List<Pair<Object, GlyphProviderDefinition.Conditional>> builders) {
		ChosenFontDefinition definition = pending;
		if (definition == null || !Minecraft.DEFAULT_FONT.equals(fontName) || builders.isEmpty()) {
			return;
		}
		Object id = builders.getLast().getFirst();
		builders.add(Pair.of(id, new GlyphProviderDefinition.Conditional(definition, NOT_UNIFORM)));
	}
}
