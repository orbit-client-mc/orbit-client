package me.hazch.pvpclient.core.hud;

import java.awt.Color;

/** The colours a rainbow goes through. Stored by constant name. */
public enum RainbowPalette {

	/** The whole colour wheel. */
	FULL("Todos"),
	/** Pinks, reds, oranges and yellows, there and back. */
	WARM("Cálidos"),
	/** Teals, blues and purples, there and back. */
	COOL("Fríos"),
	/** The whole wheel, washed out. */
	PASTEL("Pastel");

	private static final int RGB_MASK = 0xFFFFFF;
	private static final float WARM_START = 0.92F;
	private static final float WARM_SPAN = 0.24F;
	private static final float COOL_START = 0.45F;
	private static final float COOL_SPAN = 0.33F;
	private static final float COOL_SATURATION = 0.9F;
	private static final float PASTEL_SATURATION = 0.45F;

	private final String label;

	RainbowPalette(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

	/** The colour at a point of the turn, {@code position} in 0..1, as {@code 0xRRGGBB}. */
	int rgb(float position) {
		return switch (this) {
			case FULL -> hsb(position, 1.0F);
			case WARM -> hsb(WARM_START + thereAndBack(position) * WARM_SPAN, 1.0F);
			case COOL -> hsb(COOL_START + thereAndBack(position) * COOL_SPAN, COOL_SATURATION);
			case PASTEL -> hsb(position, PASTEL_SATURATION);
		};
	}

	/** 0 → 1 → 0 over a turn, so that a part of the wheel repeats without a jump. */
	private static float thereAndBack(float position) {
		return 1.0F - Math.abs(2.0F * position - 1.0F);
	}

	/** The hue wraps around by itself. */
	private static int hsb(float hue, float saturation) {
		return Color.HSBtoRGB(hue, saturation, 1.0F) & RGB_MASK;
	}
}
