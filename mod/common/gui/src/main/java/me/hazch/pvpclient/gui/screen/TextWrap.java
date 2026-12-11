package me.hazch.pvpclient.gui.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/** Word wrapping into at most a few lines; the last one ends in "…" when the text does not fit. */
public final class TextWrap {

	static final String ELLIPSIS = "…";

	private TextWrap() {
	}

	public static List<String> wrap(String text, int maxWidth, int maxLines, ToIntFunction<String> width) {
		List<String> lines = new ArrayList<>();
		String[] words = text.trim().split("\\s+");
		StringBuilder line = new StringBuilder();
		int next = 0;
		while (next < words.length && lines.size() < maxLines) {
			String candidate = line.isEmpty() ? words[next] : line + " " + words[next];
			if (width.applyAsInt(candidate) <= maxWidth || line.isEmpty()) {
				line.setLength(0);
				line.append(candidate);
				next++;
			} else {
				lines.add(line.toString());
				line.setLength(0);
			}
		}
		if (!line.isEmpty() && lines.size() < maxLines) {
			lines.add(line.toString());
		}
		boolean truncated = next < words.length;
		int last = lines.size() - 1;
		if (last >= 0 && (truncated || width.applyAsInt(lines.get(last)) > maxWidth)) {
			lines.set(last, ellipsize(lines.get(last), maxWidth, width));
		}
		return List.copyOf(lines);
	}

	private static String ellipsize(String line, int maxWidth, ToIntFunction<String> width) {
		String cut = line;
		while (!cut.isEmpty() && width.applyAsInt(cut + ELLIPSIS) > maxWidth) {
			cut = cut.substring(0, cut.length() - 1);
		}
		return cut.stripTrailing() + ELLIPSIS;
	}
}
