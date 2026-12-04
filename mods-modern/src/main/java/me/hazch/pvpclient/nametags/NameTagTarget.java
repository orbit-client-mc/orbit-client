package me.hazch.pvpclient.nametags;

import java.util.Locale;

import me.hazch.pvpclient.measure.MeasureTarget;

/** The name tag cache, as something the meter can switch. */
public final class NameTagTarget implements MeasureTarget {

	@Override
	public String label() {
		return "caché de nombres";
	}

	@Override
	public void force(boolean isOn) {
		NameTagRendering.force(isOn ? NameTagRendering.Mode.ON : NameTagRendering.Mode.OFF);
	}

	@Override
	public void release() {
		NameTagRendering.force(null);
	}

	@Override
	public long activity() {
		return NameTagRendering.namesSeen();
	}

	@Override
	public String detail(long activity, long frames) {
		return String.format(Locale.ROOT, "Dibujos de nombres: %.1f por fotograma",
				activity / (double) Math.max(1, frames));
	}
}
