package me.hazch.pvpclient.measure;

/**
 * One running measurement. It hears about the end of every frame: the time since the previous end belongs to
 * the side the target was held at, and then the target is held at the side of the next frame.
 */
public final class MeasureSession {

	private final MeasureTarget target;
	private final AbMeasurement measurement;
	/** What the target had done at the end of the previous frame, counted or not. */
	private long activitySeen;
	private long countedActivity;
	private long countedFrames;
	private long lastEnd;
	private boolean hasLastEnd;

	public MeasureSession(MeasureTarget target, AbMeasurement measurement) {
		this.target = target;
		this.measurement = measurement;
		activitySeen = target.activity();
		target.force(measurement.isOn());
	}

	/**
	 * @param isCountable false while a menu is open or the window is not in front: those frames say nothing
	 * @return true once the measurement is over, with the target released
	 */
	public boolean frameEnd(long now, boolean isCountable) {
		long activityNow = target.activity();
		long done = activityNow - activitySeen;
		activitySeen = activityNow;
		if (!isCountable) {
			// The frame in which play resumes started before it did, so it is skipped too.
			hasLastEnd = false;
			return false;
		}
		countedActivity += done;
		countedFrames++;
		if (hasLastEnd) {
			measurement.frame(now - lastEnd);
		}
		lastEnd = now;
		hasLastEnd = true;
		if (measurement.isDone()) {
			target.release();
			return true;
		}
		target.force(measurement.isOn());
		return false;
	}

	/** Stops without a result. */
	public void cancel() {
		target.release();
	}

	public AbReport report() {
		return measurement.report();
	}

	/** What the target did in the frames that counted: it stays held, and working, while a menu is open. */
	public long activity() {
		return countedActivity;
	}

	/** The frames drawn while the measurement counted, the first ones of each stretch included. */
	public long frames() {
		return countedFrames;
	}

	public MeasureTarget target() {
		return target;
	}
}
