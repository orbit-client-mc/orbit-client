package me.hazch.pvpclient.cosmetics.list;

import java.util.Optional;

/** Why a player has a badge, with the name the list uses for it. */
public enum BadgeKind {

	DONOR("donor"),
	CONTRIBUTOR("contributor");

	private final String id;

	BadgeKind(String id) {
		this.id = id;
	}

	public String id() {
		return id;
	}

	/** Empty for a kind this version does not know, which a newer list may hold. */
	public static Optional<BadgeKind> byId(String id) {
		for (BadgeKind kind : values()) {
			if (kind.id.equals(id)) {
				return Optional.of(kind);
			}
		}
		return Optional.empty();
	}
}
