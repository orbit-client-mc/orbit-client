package me.hazch.pvpclient.visual;

import java.util.Objects;

/**
 * Where a tooltip taller than the screen is drawn, and how far the wheel has taken it. Each frame the screen names
 * the hovered item with {@link #hover}, and the tooltip drawn next with {@link #place} is that item's. Client thread
 * only.
 */
final class TooltipScroll {
	/** The tooltip's own padding around its text, which the game also leaves at the bottom of the screen. */
	static final int MARGIN = 3;
	/** Pixels moved by one notch of the wheel: two lines. */
	static final int STEP = 20;
	private static final int MIN_BAR = 8;

	/** The item whose tooltip comes next. */
	private Object expected;
	/** The item the offset belongs to. */
	private Object owner;
	private double offset;
	private int excess;

	/** Where to draw the text, and the bar beside it; no bar when {@code barBottom} is not below {@code barTop}. */
	record Placement(int top, int barTop, int barBottom) {
		boolean hasBar() {
			return barBottom > barTop;
		}

		private static Placement at(int top) {
			return new Placement(top, 0, 0);
		}
	}

	/** Before the screen asks for the tooltip of {@code item}; {@code null} when it shows none. */
	void hover(Object item) {
		if (!Objects.equals(item, owner)) {
			owner = item;
			offset = 0;
			excess = 0;
		}
		expected = item;
	}

	/** A tooltip of {@code height} that the game would draw at {@code gameTop}. */
	Placement place(int height, int screenHeight, int gameTop) {
		boolean ofTheItem = expected != null;
		expected = null;
		int content = height + 2 * MARGIN;
		int outside = Math.max(0, content - screenHeight);
		if (ofTheItem) {
			excess = outside;
		}
		if (outside == 0) {
			return Placement.at(gameTop);
		}
		if (!ofTheItem) {
			return Placement.at(MARGIN);
		}
		offset = Math.min(offset, outside);
		int track = screenHeight - 2 * MARGIN;
		int bar = Math.max(MIN_BAR, track * screenHeight / content);
		int barTop = MARGIN + (int) Math.round((track - bar) * offset / outside);
		return new Placement(MARGIN - (int) Math.round(offset), barTop, barTop + bar);
	}

	/** The wheel turned over {@code item}, positive upwards; true when its tooltip takes it. */
	boolean scroll(Object item, double amount) {
		if (item == null || !item.equals(owner) || excess == 0 || amount == 0) {
			return false;
		}
		offset = Math.clamp(offset - amount * STEP, 0, excess);
		return true;
	}
}
