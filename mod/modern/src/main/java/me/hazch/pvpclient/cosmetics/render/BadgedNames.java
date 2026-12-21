package me.hazch.pvpclient.cosmetics.render;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import me.hazch.pvpclient.cosmetics.list.BadgeKind;
import net.minecraft.network.chat.Component;

/**
 * The names with an icon, kept per player while their name stays equal. The game builds a new name every frame; giving
 * back the same text keeps what the game and the name tag cache work out per text (its glyphs, its width) from being
 * worked out again for every frame. Render thread only.
 */
final class BadgedNames {

	/** Past this many players the names are all forgotten, so players who left are not kept. */
	private static final int MAX_PLAYERS = 512;

	private record Entry(Component source, BadgeKind kind, Component badged) {
	}

	private final Function<UUID, BadgeKind> kinds;
	private final Map<UUID, Entry> entries = new HashMap<>();

	BadgedNames(Function<UUID, BadgeKind> kinds) {
		this.kinds = kinds;
	}

	/** {@code name} with the icon of {@code player}, or {@code name} itself when they have none. */
	Component of(UUID player, Component name) {
		if (name == null || player == null) {
			return name;
		}
		BadgeKind kind = kinds.apply(player);
		if (kind == null) {
			return name;
		}
		Entry entry = entries.get(player);
		if (entry != null && entry.kind() == kind && (entry.source() == name || entry.source().equals(name))) {
			return entry.badged();
		}
		if (entries.size() >= MAX_PLAYERS) {
			entries.clear();
		}
		Component badged = NameBadges.decorate(name, kind);
		entries.put(player, new Entry(name, kind, badged));
		return badged;
	}
}
