package me.hazch.pvpclient.measure;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The report of a measurement, as lines of chat. */
public final class MeasureText {

	/** From this share of the frame rate limit on, the limit may be hiding the difference. */
	private static final double NEAR_LIMIT = 0.95;
	private static final double MILLIS_PER_SECOND = 1_000.0;

	private MeasureText() {
	}

	/**
	 * @param framerateLimit the game's frame rate limit, or 0 when there is none
	 */
	public static List<String> lines(String label, AbReport report, long activity, String detail, int framerateLimit) {
		List<String> lines = new ArrayList<>();
		lines.add("Orbit · medición de " + label + ": " + report.pairs() + " pares");
		lines.add(side("Encendido", report.on()));
		lines.add(side("Apagado", report.off()));
		lines.add(String.format(Locale.ROOT,
				"Diferencia por par (encendido − apagado): %+.2f ms (mitad central de %+.2f a %+.2f); "
						+ "más rápido encendido en %d de %d",
				report.medianDifferenceMs(), report.lowDifferenceMs(), report.highDifferenceMs(),
				report.pairsOnFaster(), report.pairs()));
		if (!detail.isEmpty()) {
			lines.add(detail);
		}
		if (activity == 0) {
			lines.add("No hubo nada que medir: lo que se mide no llegó a ejecutarse.");
		} else {
			lines.add("Resultado: " + verdict(report.verdict()));
			if (report.pairs() >= AbReport.MIN_PAIRS) {
				lines.add(chance(report.chance()));
			}
		}
		if (isAtLimit(report, framerateLimit)) {
			lines.add("Ojo: los FPS rozaban el límite de " + framerateLimit
					+ " FPS, que puede tapar la diferencia. Súbelo o quítalo y repite.");
		}
		return lines;
	}

	private static String side(String name, AbReport.Side side) {
		return String.format(Locale.ROOT, "%s: mediana %.2f ms (%.0f FPS); el 1 %% más lento, desde %.2f ms; %d fotogramas",
				name, side.medianMs(), fps(side.medianMs()), side.p99Ms(), side.frames());
	}

	private static String verdict(AbReport.Verdict verdict) {
		return switch (verdict) {
			case FASTER -> "más rápido encendido";
			case SLOWER -> "más lento encendido";
			case NO_DIFFERENCE -> "sin diferencia clara";
			case NOT_ENOUGH -> "faltan datos; mide más segundos y sin abrir menús";
		};
	}

	/** How often two equal sides would split the pairs like this, in words anybody can weigh. */
	private static String chance(double chance) {
		long oneIn = Math.round(1 / chance);
		return oneIn < 2 ? "Sin ninguna diferencia real, un reparto así de los pares sale casi siempre."
				: "Sin ninguna diferencia real, un reparto así de los pares sale 1 de cada " + oneIn + " veces.";
	}

	private static boolean isAtLimit(AbReport report, int framerateLimit) {
		double fastest = Math.max(fps(report.on().medianMs()), fps(report.off().medianMs()));
		return framerateLimit > 0 && fastest >= NEAR_LIMIT * framerateLimit;
	}

	private static double fps(double frameMs) {
		return frameMs <= 0 ? 0 : MILLIS_PER_SECOND / frameMs;
	}
}
