package me.hazch.pvpclient.probe;

import java.util.Locale;

import me.hazch.pvpclient.measure.MeasureTarget;

/**
 * Leaves one part of the frame out while the meter holds it on, so the difference between the two sides is what
 * that part costs in the scene being played. Only the meter moves it: there is no card and nothing is saved.
 * Render thread only.
 */
public final class CostProbe implements MeasureTarget {

	private final String label;
	private final String unit;
	private boolean isHeld;
	private boolean isOn;
	private long work;
	private long workAtHold;
	private long considered;

	/**
	 * @param unit what {@link #shouldSkip()} counts, as the report names it
	 */
	public CostProbe(String label, String unit) {
		this.label = label;
		this.unit = unit;
	}

	/** Whether a measurement is running; outside one, the game is never touched. */
	public boolean isHeld() {
		return isHeld;
	}

	/** Something that might have been skippable was looked at. */
	public void consider() {
		if (isHeld) {
			considered++;
		}
	}

	/**
	 * Called where the measured work is about to happen.
	 *
	 * @return whether to leave it out this time
	 */
	public boolean shouldSkip() {
		if (!isHeld) {
			return false;
		}
		work++;
		return isOn;
	}

	@Override
	public String label() {
		return label;
	}

	@Override
	public void force(boolean on) {
		if (!isHeld) {
			isHeld = true;
			workAtHold = work;
			considered = 0;
		}
		isOn = on;
	}

	@Override
	public void release() {
		isHeld = false;
		isOn = false;
	}

	@Override
	public long activity() {
		return work;
	}

	@Override
	public String detail(long activity, long frames) {
		String line = String.format(Locale.ROOT, "%s: %.1f por fotograma", unit, activity / (double) Math.max(1, frames));
		if (considered == 0) {
			return line;
		}
		// Over the whole measurement, pauses included: a share barely moves with them.
		return line + String.format(Locale.ROOT, " (el %.0f %% de las que había)",
				100.0 * (work - workAtHold) / considered);
	}
}
