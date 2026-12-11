package me.hazch.pvpclient.gui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.lang.LangFile;
import me.hazch.pvpclient.gui.render.GlyphAtlas;
import me.hazch.pvpclient.gui.render.UiFont;
import me.hazch.pvpclient.gui.render.UiFonts;
import org.junit.jupiter.api.Test;

/**
 * Measures every text of {@code lang/1.8.9} with the module screen's real font, as its cards lay them out: names on
 * one line, descriptions in at most two, at the usual interface sizes. In the root project because it needs the
 * language files and the screen's package-private layout.
 */
class CardTextFitTest {

	private static final Path LANG_FOLDER = Path.of("..", "..", "lang", "1.8.9");

	/** The module screen's own numbers (see ModulesView). */
	private static final int PANEL_WIDTH = 1000;
	private static final int PANEL_PADDING = 20;
	private static final int MIN_CARD_WIDTH = 200;
	private static final int GAP = 12;
	private static final int CARD_HEIGHT = 156;
	private static final int MAX_COLUMNS = 3;
	private static final int CARD_PADDING = 14;
	private static final int NAME_PIXELS = 14;
	private static final int DESCRIPTION_PIXELS = 12;
	private static final int DESCRIPTION_LINES = 2;

	/** Interface scales from small to large windows. */
	private static final float[] SCALES = {1.0F, 1.125F, 1.25F, 1.5F, 1.75F, 2.0F};
	/** Room so that a text just at the edge at one size is not cut at another. */
	private static final float MARGIN = 0.97F;

	private static Map<String, Map<String, String>> texts() throws IOException {
		Map<String, Map<String, String>> byFile = new TreeMap<>();
		try (Stream<Path> paths = Files.list(LANG_FOLDER)) {
			for (Path path : paths.filter(path -> path.toString().endsWith(".json")).toList()) {
				byFile.put(path.getFileName().toString(), LangFile.parse(Files.readAllBytes(path)).entries());
			}
		}
		return byFile;
	}

	private static int round(float value) {
		return Math.round(value);
	}

	@Test
	void everyTextFitsItsCardAtEveryInterfaceSize() throws IOException {
		List<String> cut = new ArrayList<>();
		for (float scale : SCALES) {
			int cardWidth = CardGrid.of(round(PANEL_WIDTH * scale) - 2 * round(PANEL_PADDING * scale), 1,
				round(MIN_CARD_WIDTH * scale), round(GAP * scale), round(CARD_HEIGHT * scale), MAX_COLUMNS).cardWidth();
			int width = round((cardWidth - 2 * round(CARD_PADDING * scale)) * MARGIN);
			UiFont name = UiFonts.get(UiFonts.Face.SEMIBOLD, round(NAME_PIXELS * scale));
			UiFont description = UiFonts.get(UiFonts.Face.REGULAR, round(DESCRIPTION_PIXELS * scale));
			texts().forEach((file, entries) -> entries.forEach((key, text) -> {
				boolean isCut = key.endsWith(".description")
					? TextWrap.wrap(text, width, DESCRIPTION_LINES, description::width).getLast().endsWith(TextWrap.ELLIPSIS)
					: name.width(text) > width;
				if (isCut) {
					cut.add(file + " " + key + " at scale " + scale);
				}
			}));
		}
		assertThat(cut).as("texts that would be cut on their card; shorten them").isEmpty();
	}

	@Test
	void everyCharacterHasAGlyph() throws IOException {
		List<String> missing = new ArrayList<>();
		texts().forEach((file, entries) -> entries.forEach((key, text) -> text.chars()
			.filter(c -> GlyphAtlas.CHARACTERS.indexOf(c) < 0)
			.forEach(c -> missing.add(file + " " + key + ": '" + (char) c + "' (U+" + Integer.toHexString(c) + ")"))));
		assertThat(missing).as("characters the menu font cannot draw (they show as ?)").isEmpty();
	}
}
