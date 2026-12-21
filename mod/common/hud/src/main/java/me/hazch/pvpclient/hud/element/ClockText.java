package me.hazch.pvpclient.hud.element;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** How the clock element writes the time. */
public final class ClockText {

	public enum Format {
		H24,
		H12
	}

	private static final DateTimeFormatter H24 = formatter("HH:mm");
	private static final DateTimeFormatter H24_SECONDS = formatter("HH:mm:ss");
	private static final DateTimeFormatter H12 = formatter("h:mm a");
	private static final DateTimeFormatter H12_SECONDS = formatter("h:mm:ss a");

	private static final DateTimeFormatter DATE = formatter("dd/MM/yyyy");

	private ClockText() {
	}

	public static String date(LocalDate date) {
		return DATE.format(date);
	}

	public static String of(LocalTime time, Format format, boolean seconds) {
		DateTimeFormatter formatter = switch (format) {
			case H24 -> seconds ? H24_SECONDS : H24;
			case H12 -> seconds ? H12_SECONDS : H12;
		};
		return formatter.format(time);
	}

	/** US English so the day halves read AM and PM whatever the system language is. */
	private static DateTimeFormatter formatter(String pattern) {
		return DateTimeFormatter.ofPattern(pattern, Locale.US);
	}
}
