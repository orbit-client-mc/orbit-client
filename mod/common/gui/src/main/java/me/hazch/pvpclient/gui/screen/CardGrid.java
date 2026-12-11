package me.hazch.pvpclient.gui.screen;

/**
 * Card positions in the module screen's grid: as many columns of at least {@code minCardWidth} as fit (up to
 * {@code maxColumns}), sharing the width, in reading order.
 */
public record CardGrid(int columns, int cardWidth, int cardHeight, int gap, int count) {

	public static CardGrid of(int areaWidth, int count, int minCardWidth, int gap, int cardHeight, int maxColumns) {
		int fit = (areaWidth + gap) / (minCardWidth + gap);
		int columns = Math.max(1, Math.min(maxColumns, fit));
		int cardWidth = (areaWidth - gap * (columns - 1)) / columns;
		return new CardGrid(columns, cardWidth, cardHeight, gap, count);
	}

	public int x(int index) {
		return index % columns * (cardWidth + gap);
	}

	public int y(int index) {
		return index / columns * (cardHeight + gap);
	}

	int rows() {
		return (count + columns - 1) / columns;
	}

	public int contentHeight() {
		return rows() == 0 ? 0 : rows() * cardHeight + (rows() - 1) * gap;
	}
}
