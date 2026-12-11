package me.hazch.pvpclient.nametags;

import java.util.Locale;

/**
 * Counters since the last reset. The time per drawn name is the time of every text pass of the frame
 * (name tags, but also signs and any other submitted text, plus eviction) divided by the names drawn,
 * so it changes with the scene: compare the cache on and off only in the same place and view.
 */
final class NameTagStats {
	private long draws;
	private long hits;
	private long stored;
	private long skipped;
	private long nanos;
	private long verified;
	private long mismatches;

	void draw() {
		draws++;
	}

	void hit() {
		hits++;
	}

	void stored() {
		stored++;
	}

	void skipped() {
		skipped++;
	}

	void pass(long elapsedNanos) {
		nanos += elapsedNanos;
	}

	void verified(boolean matched) {
		verified++;
		if (!matched) {
			mismatches++;
		}
	}

	long draws() {
		return draws;
	}

	double microsPerDraw() {
		return draws == 0 ? 0 : nanos / 1000.0 / draws;
	}

	double hitPercent() {
		return draws == 0 ? 0 : hits * 100.0 / draws;
	}

	String summary() {
		return String.format(Locale.ROOT,
				"dibujos=%d us_por_dibujo=%.2f aciertos=%.1f%% guardados=%d sin_cache=%d verificados=%d distintos=%d",
				draws, microsPerDraw(), hitPercent(), stored, skipped, verified, mismatches);
	}

	void reset() {
		draws = 0;
		hits = 0;
		stored = 0;
		skipped = 0;
		nanos = 0;
		verified = 0;
		mismatches = 0;
	}
}
