package me.hazch.pvpclient.scoreboard;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/** Which scores the sidebar lists, and in what order: the same rules as vanilla. */
public final class SidebarRows {

	/** Vanilla shows at most this many lines. */
	public static final int MAX = 15;

	private SidebarRows() {
	}

	/**
	 * For a scoreboard that already returns its scores sorted (1.8.9).
	 *
	 * @param ascending the objective's scores as the scoreboard returns them, lowest first
	 * @return the lines from top to bottom: highest first, without hidden ({@code #}) or ownerless ones
	 */
	public static <T> List<T> visible(Collection<T> ascending, Function<T, String> ownerOf) {
		List<T> shown = shown(ascending, ownerOf);
		List<T> top = new ArrayList<>(shown.subList(Math.max(0, shown.size() - MAX), shown.size()));
		Collections.reverse(top);
		return top;
	}

	/**
	 * For a scoreboard that returns its scores in no particular order (26.3).
	 *
	 * @return the lines from top to bottom: highest value first, ties by owner ignoring case, without hidden
	 *     ({@code #}) or ownerless ones
	 */
	public static <T> List<T> ranked(Collection<T> scores, Function<T, String> ownerOf, ToIntFunction<T> valueOf) {
		List<T> shown = shown(scores, ownerOf);
		shown.sort(Comparator.comparingInt(valueOf).reversed().thenComparing(ownerOf, String.CASE_INSENSITIVE_ORDER));
		return shown.size() > MAX ? new ArrayList<>(shown.subList(0, MAX)) : shown;
	}

	private static <T> List<T> shown(Collection<T> scores, Function<T, String> ownerOf) {
		List<T> shown = new ArrayList<>(scores.size());
		for (T score : scores) {
			String owner = ownerOf.apply(score);
			if (owner != null && !owner.startsWith("#")) {
				shown.add(score);
			}
		}
		return shown;
	}
}
