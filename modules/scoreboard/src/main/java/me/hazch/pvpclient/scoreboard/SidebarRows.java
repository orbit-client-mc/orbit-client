package me.hazch.pvpclient.scoreboard;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

/** Which scores the sidebar lists, and in what order: the same rules as vanilla. */
final class SidebarRows {

	/** Vanilla shows at most this many lines. */
	static final int MAX = 15;

	private SidebarRows() {
	}

	/**
	 * @param ascending the objective's scores as the scoreboard returns them, lowest first
	 * @return the lines from top to bottom: highest first, without hidden ({@code #}) or ownerless ones
	 */
	static <T> List<T> visible(Collection<T> ascending, Function<T, String> ownerOf) {
		List<T> shown = new ArrayList<>(ascending.size());
		for (T score : ascending) {
			String owner = ownerOf.apply(score);
			if (owner != null && !owner.startsWith("#")) {
				shown.add(score);
			}
		}
		List<T> top = new ArrayList<>(shown.subList(Math.max(0, shown.size() - MAX), shown.size()));
		Collections.reverse(top);
		return top;
	}
}
