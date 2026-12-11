package me.hazch.pvpclient.gui.render;

/** One sized font of the screens: its {@link GlyphAtlas} as a GL texture, drawn at whole pixels. */
public final class UiFont {

	private final GlyphAtlas atlas;
	private int texture = -1;

	UiFont(GlyphAtlas atlas) {
		this.atlas = atlas;
	}

	public int width(String text) {
		return atlas.textWidth(text);
	}

	public int ascent() {
		return atlas.ascent();
	}

	public int lineHeight() {
		return atlas.ascent() + atlas.descent();
	}

	/** Draws with the top of the line at {@code top}. */
	public void draw(UiRenderer ui, String text, float x, float top, int argb) {
		drawOnBaseline(ui, text, x, Math.round(top) + atlas.ascent(), argb);
	}

	/** Draws vertically centred (on the capitals) in a box starting at {@code boxTop}. */
	public void drawCentered(UiRenderer ui, String text, float x, float boxTop, float boxHeight, int argb) {
		drawOnBaseline(ui, text, x, Math.round(boxTop + (boxHeight + atlas.capHeight()) / 2.0F), argb);
	}

	public void drawOnBaseline(UiRenderer ui, String text, float x, float baseline, int argb) {
		if (texture < 0) {
			texture = Textures.upload(atlas.pixels(), atlas.width(), atlas.height());
		}
		float u = 1.0F / atlas.width();
		float v = 1.0F / atlas.height();
		int pen = Math.round(x);
		int base = Math.round(baseline);
		for (int i = 0; i < text.length(); i++) {
			GlyphAtlas.Glyph glyph = atlas.glyph(text.charAt(i));
			if (glyph == null) {
				continue;
			}
			if (glyph.width() > 0) {
				float gx = pen + glyph.offsetX();
				float gy = base + glyph.offsetY();
				ui.quad(texture, gx, gy, gx + glyph.width(), gy + glyph.height(), glyph.x() * u, glyph.y() * v,
					(glyph.x() + glyph.width()) * u, (glyph.y() + glyph.height()) * v, argb);
			}
			pen += glyph.advance();
		}
	}
}
