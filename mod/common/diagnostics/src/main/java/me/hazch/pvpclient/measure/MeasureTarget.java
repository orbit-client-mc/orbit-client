package me.hazch.pvpclient.measure;

/** Something the meter can switch on and off without touching the saved option. Render thread only. */
public interface MeasureTarget {

	/** What the report calls it. */
	String label();

	/** Holds it on or off, whatever the saved option says. Called after every frame. */
	void force(boolean isOn);

	/** Goes back to the saved option. */
	void release();

	/** Grows while the measured thing has work; the same value at the end means there was nothing to measure. */
	long activity();

	/**
	 * One line for the report, or empty.
	 *
	 * @param activity how much {@link #activity()} grew in the frames that counted
	 * @param frames   how many frames counted
	 */
	default String detail(long activity, long frames) {
		return "";
	}
}
