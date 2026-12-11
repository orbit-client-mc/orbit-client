package me.hazch.pvpclient.measure;

/**
 * Changes nothing: both sides are the same game. Whatever difference it shows is the noise of the scene, and a
 * real measurement has to beat it.
 */
public final class ControlTarget implements MeasureTarget {

	private long frames;

	@Override
	public String label() {
		return "control (no cambia nada)";
	}

	@Override
	public void force(boolean isOn) {
		frames++;
	}

	@Override
	public void release() {
	}

	@Override
	public long activity() {
		return frames;
	}
}
