package me.hazch.pvpclient.font;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

import com.mojang.blaze3d.font.GlyphProvider;
import net.minecraft.server.packs.resources.ResourceManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** One provider that fails to load takes the game's whole default font with it, so this one must never fail. */
class ChosenFontDefinitionTest {

	private static final int OVERSAMPLE = 2;

	private static byte[] geist() throws IOException {
		try (InputStream in = FontFace.GEIST.openBundled()) {
			return in.readAllBytes();
		}
	}

	private static GlyphProvider load(byte[] data) throws IOException {
		FontChoice choice = new FontChoice(data, 100, true, null, "test");
		return new ChosenFontDefinition(choice, OVERSAMPLE).unpack().left().orElseThrow()
			.load(ResourceManager.Empty.INSTANCE);
	}

	@BeforeEach
	void forgetEarlierRejections() {
		FontInjection.takeRejected();
	}

	@Test
	void aGoodFontGivesItsGlyphs() throws IOException {
		GlyphProvider provider = load(geist());
		try {
			assertThat(provider.getSupportedGlyphs()).contains((int) 'A');
			assertThat(FontInjection.takeRejected()).isEmpty();
		} finally {
			provider.close();
		}
	}

	@ParameterizedTest
	@ValueSource(ints = {64, 4096, 20_000, 60_000})
	void aBrokenFontGivesNoGlyphsAndIsReportedInsteadOfFailing(int keptBytes) throws IOException {
		byte[] truncated = Arrays.copyOf(geist(), keptBytes);

		GlyphProvider provider = load(truncated);

		try {
			assertThat(provider.getSupportedGlyphs()).isEmpty();
			assertThat(FontInjection.takeRejected()).isPresent();
		} finally {
			provider.close();
		}
	}
}
