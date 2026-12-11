package me.hazch.pvpclient.measure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class AbReportTest {

	private static AbReport report(int pairs, int faster, int slower, double difference) {
		return new AbReport(pairs, faster, slower, difference, difference - 0.1, difference + 0.1,
				new AbReport.Side(5_000, 8.0, 12.5), new AbReport.Side(4_900, 8.4, 13.0));
	}

	/** The run that the old fixed share of 80 % called "no clear difference": chance does this 1 time in 400. */
	@Test
	void aLongRunNeedsASmallerShareOfThePairs() {
		assertThat(report(45, 33, 12, -0.13).verdict()).isEqualTo(AbReport.Verdict.FASTER);
		assertThat(report(45, 12, 33, 0.13).verdict()).isEqualTo(AbReport.Verdict.SLOWER);
	}

	/** The numbers the README gives: 32 of 45 pairs are enough and 31 are not. */
	@Test
	void theLineForFortyFivePairsIsAtThirtyTwo() {
		assertThat(report(45, 32, 13, -0.13).verdict()).isEqualTo(AbReport.Verdict.FASTER);
		assertThat(report(45, 31, 14, -0.13).verdict()).isEqualTo(AbReport.Verdict.NO_DIFFERENCE);
	}

	/** Chance gives 12 of 15 one time in 28: the old share took it for a result. */
	@Test
	void aShortRunNeedsALargerShareOfThePairs() {
		assertThat(report(15, 12, 3, -0.15).verdict()).isEqualTo(AbReport.Verdict.NO_DIFFERENCE);
		assertThat(report(15, 13, 2, -0.15).verdict()).isEqualTo(AbReport.Verdict.FASTER);
	}

	@Test
	void chanceIsHowOftenEqualSidesSplitThePairsThatUnevenly() {
		assertThat(report(15, 12, 3, -0.15).chance()).isEqualTo(2 * 576 / 32_768.0, within(1e-12));
		assertThat(report(15, 3, 12, 0.15).chance()).isEqualTo(2 * 576 / 32_768.0, within(1e-12));
		assertThat(report(45, 33, 12, -0.13).chance()).isBetween(0.002, 0.003);
		assertThat(report(45, 23, 22, 0).chance()).isEqualTo(1.0);
	}

	@Test
	void pairsThatTieAreLeftOut() {
		assertThat(report(15, 8, 0, -0.15).chance()).isEqualTo(2 / 256.0, within(1e-12));
	}

	@Test
	void anEvenSplitIsNotAResult() {
		assertThat(report(45, 23, 22, -0.02).verdict()).isEqualTo(AbReport.Verdict.NO_DIFFERENCE);
	}

	@Test
	void theMiddleDifferenceMustPointTheSameWayAsThePairs() {
		assertThat(report(45, 33, 12, 0.05).verdict()).isEqualTo(AbReport.Verdict.NO_DIFFERENCE);
	}
}
