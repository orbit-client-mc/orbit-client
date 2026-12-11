package me.hazch.pvpclient.measure;

/**
 * What an {@link AbMeasurement} saw. Differences are "on minus off" in milliseconds per frame, taken inside each
 * pair of neighbouring stretches, so negative means that being on was faster.
 *
 * @param medianDifferenceMs the middle difference of the pairs
 * @param lowDifferenceMs    a quarter of the pairs are below this
 * @param highDifferenceMs   a quarter of the pairs are above this
 */
public record AbReport(int pairs, int pairsOnFaster, int pairsOnSlower, double medianDifferenceMs, double lowDifferenceMs,
		double highDifferenceMs, Side on, Side off) {

	/** Below this many pairs, chance alone points one way too often to say anything. */
	static final int MIN_PAIRS = 8;
	/** A split of the pairs counts as a result when chance alone gives one that uneven less often than this. */
	static final double MAX_CHANCE = 0.01;

	enum Verdict {
		NOT_ENOUGH,
		NO_DIFFERENCE,
		FASTER,
		SLOWER
	}

	/** The counted frames of one side. */
	record Side(int frames, double medianMs, double p99Ms) {
	}

	Verdict verdict() {
		if (pairs < MIN_PAIRS) {
			return Verdict.NOT_ENOUGH;
		}
		if (chance() >= MAX_CHANCE) {
			return Verdict.NO_DIFFERENCE;
		}
		if (pairsOnFaster > pairsOnSlower && medianDifferenceMs < 0) {
			return Verdict.FASTER;
		}
		if (pairsOnSlower > pairsOnFaster && medianDifferenceMs > 0) {
			return Verdict.SLOWER;
		}
		return Verdict.NO_DIFFERENCE;
	}

	/**
	 * How often two equal sides would split the pairs at least this unevenly, to either side (a sign test). The
	 * order inside each pair is random, so with no real difference each pair is a coin toss. Pairs that tie say
	 * nothing and are left out.
	 */
	double chance() {
		int decided = pairsOnFaster + pairsOnSlower;
		int larger = Math.max(pairsOnFaster, pairsOnSlower);
		double ways = 1;
		double tail = 0;
		for (int heads = 0; heads <= decided; heads++) {
			if (heads >= larger) {
				tail += ways;
			}
			ways = ways * (decided - heads) / (heads + 1);
		}
		return Math.min(1, 2 * tail / Math.pow(2, decided));
	}
}
