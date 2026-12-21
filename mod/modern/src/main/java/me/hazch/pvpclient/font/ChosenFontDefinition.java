package me.hazch.pvpclient.font;

import java.io.IOException;

import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.datafixers.util.Either;
import it.unimi.dsi.fastutil.ints.IntSets;
import net.minecraft.client.gui.font.providers.GlyphProviderDefinition;
import net.minecraft.client.gui.font.providers.GlyphProviderType;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The chosen font as one of the game's provider definitions, made in code instead of read from a font file. Its
 * loader never fails: in the game, one provider that fails to load takes the whole default font with it, so a font
 * FreeType refuses becomes a provider with no glyphs and is reported to {@link FontInjection}.
 *
 * @param oversample pixels per GUI pixel the glyphs are drawn at, the GUI scale, so that GUI text is pixel for pixel
 */
record ChosenFontDefinition(FontChoice choice, int oversample) implements GlyphProviderDefinition {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Font");
	private static final GlyphProvider NO_GLYPHS = () -> IntSets.EMPTY_SET;

	/** Only for writing a definition out, which the game never does with this one. */
	@Override
	public GlyphProviderType type() {
		return GlyphProviderType.TTF;
	}

	@Override
	public Either<Loader, Reference> unpack() {
		return Either.left(resources -> load());
	}

	private GlyphProvider load() {
		try {
			return FreeTypeFonts.load(choice.data(), choice.sizePercent(), oversample);
		} catch (IOException | RuntimeException e) {
			LOGGER.error("The game cannot draw with the font {}; keeping its own", choice.name(), e);
			FontInjection.reject(choice);
			return NO_GLYPHS;
		}
	}
}
