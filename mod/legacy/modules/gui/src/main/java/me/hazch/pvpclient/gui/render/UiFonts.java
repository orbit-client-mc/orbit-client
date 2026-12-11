package me.hazch.pvpclient.gui.render;

import java.awt.Font;
import java.awt.FontFormatException;
import java.io.IOException;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Geist (SIL Open Font License, bundled with its licence under {@code assets/pvpclient-gui/font/}) at the
 * weights and pixel sizes the screens ask for, each built once. If a file cannot be read the platform sans serif
 * stands in. Render thread only.
 */
public final class UiFonts {

	/** The bundled faces. */
	public enum Face {
		REGULAR("Geist-Regular.ttf"),
		MEDIUM("Geist-Medium.ttf"),
		SEMIBOLD("Geist-SemiBold.ttf"),
		MONO("GeistMono-Medium.ttf");

		private final String file;

		Face(String file) {
			this.file = file;
		}
	}

	private static final String FONT_DIR = "/assets/pvpclient-gui/font/";
	private static final Logger LOGGER = LogManager.getLogger("PvPClient/GUI");

	private static final Map<Face, Font> BASE = new EnumMap<>(Face.class);
	private static final Map<Long, UiFont> SIZED = new HashMap<>();

	private UiFonts() {
	}

	public static UiFont get(Face face, int pixels) {
		long key = (long) face.ordinal() << 32 | pixels;
		return SIZED.computeIfAbsent(key, k -> new UiFont(GlyphAtlas.build(base(face).deriveFont((float) pixels))));
	}

	/** The face's file as a one point font, also for the game's text (the font module). */
	public static Font load(Face face) throws IOException, FontFormatException {
		try (InputStream in = UiFonts.class.getResourceAsStream(FONT_DIR + face.file)) {
			if (in == null) {
				throw new IOException("Missing font " + face.file);
			}
			return Font.createFont(Font.TRUETYPE_FONT, in);
		}
	}

	private static Font base(Face face) {
		return BASE.computeIfAbsent(face, f -> {
			try {
				return load(f);
			} catch (IOException | FontFormatException e) {
				LOGGER.error("Could not load {}, using the system sans serif", f.file, e);
				return new Font(Font.SANS_SERIF, f == Face.REGULAR ? Font.PLAIN : Font.BOLD, 1);
			}
		});
	}
}
