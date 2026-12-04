package me.hazch.pvpclient.cosmetics.list;

import java.util.Map;
import java.util.UUID;

/** Who has a badge. A newer list has a higher {@code sequence}. */
public record BadgeList(long sequence, Map<UUID, BadgeKind> entries) {

	public static final BadgeList EMPTY = new BadgeList(0, Map.of());

	public BadgeList {
		entries = Map.copyOf(entries);
	}
}
