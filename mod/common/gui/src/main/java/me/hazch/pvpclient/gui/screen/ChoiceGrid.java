package me.hazch.pvpclient.gui.screen;

/** How a choice with too many values for one row of segments is laid out: equal cells, as many per row as fit. */
public record ChoiceGrid(int columns, int rows) {

	/**
	 * @param count  how many values, at least 1
	 * @param widest width the widest value needs, over 0
	 * @param width  width of a row
	 */
	public static ChoiceGrid of(int count, int widest, int width) {
		int columns = Math.max(1, Math.min(count, width / widest));
		return new ChoiceGrid(columns, (count + columns - 1) / columns);
	}
}
