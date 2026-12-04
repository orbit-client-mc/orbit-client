package me.hazch.pvpclient.measure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MeasureTextTest {

	private static final int UNLIMITED = 0;

	private static AbReport report(int pairs, int faster, int slower, double difference) {
		return new AbReport(pairs, faster, slower, difference, difference - 0.1, difference + 0.1,
				new AbReport.Side(5_000, 8.0, 12.5), new AbReport.Side(4_900, 8.4, 13.0));
	}

	private static String text(AbReport report, long activity, int framerateLimit) {
		return String.join("\n", MeasureText.lines("caché de nombres", report, activity, "", framerateLimit));
	}

	@Test
	void givesBothSidesAndTheDifference() {
		String text = text(report(15, 14, 1, -0.4), 100, UNLIMITED);

		assertThat(text).contains("caché de nombres", "15 pares", "8.00 ms (125 FPS)", "8.40 ms (119 FPS)",
				"12.50 ms", "-0.40 ms", "14 de 15", "Resultado: más rápido encendido");
	}

	@Test
	void saysWhenItIsSlower() {
		assertThat(text(report(15, 1, 14, 0.4), 100, UNLIMITED)).contains("Resultado: más lento encendido", "+0.40 ms");
	}

	@Test
	void saysWhenThereIsNoClearDifference() {
		assertThat(text(report(15, 8, 7, -0.05), 100, UNLIMITED)).contains("Resultado: sin diferencia clara");
	}

	@Test
	void saysHowOftenChanceAloneGivesThatSplit() {
		assertThat(text(report(15, 12, 3, -0.15), 100, UNLIMITED))
				.contains("Resultado: sin diferencia clara", "sale 1 de cada 28 veces");
		assertThat(text(report(15, 8, 7, -0.05), 100, UNLIMITED)).contains("sale casi siempre");
		assertThat(text(report(3, 3, 0, -1.0), 100, UNLIMITED)).doesNotContain("un reparto así");
	}

	@Test
	void asksForMoreWhenThereAreTooFewPairs() {
		assertThat(text(report(3, 3, 0, -1.0), 100, UNLIMITED)).contains("Resultado: faltan datos");
	}

	@Test
	void givesNoResultWhenThereWasNothingToMeasure() {
		String text = text(report(15, 14, 1, -0.4), 0, UNLIMITED);

		assertThat(text).contains("No hubo nada que medir").doesNotContain("Resultado:", "un reparto así");
	}

	@Test
	void warnsWhenTheFrameRateWasAtTheLimit() {
		assertThat(text(report(15, 8, 7, 0), 100, 120)).contains("límite de 120 FPS");
		assertThat(text(report(15, 8, 7, 0), 100, 240)).doesNotContain("límite de");
		assertThat(text(report(15, 8, 7, 0), 100, UNLIMITED)).doesNotContain("límite de");
	}

	@Test
	void addsTheDetailLineOfWhatWasMeasured() {
		assertThat(MeasureText.lines("caché de nombres", report(15, 8, 7, 0), 100, "Dibujos de nombres: 100", 0))
				.contains("Dibujos de nombres: 100");
	}
}
