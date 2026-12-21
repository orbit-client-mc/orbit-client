package me.hazch.pvpclient.nametags;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import me.hazch.pvpclient.cosmetics.list.BadgeKind;
import me.hazch.pvpclient.cosmetics.render.NameBadges;
import net.minecraft.client.resources.language.FormattedBidiReorder;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** A name tag with a badge icon is reused by the name tag cache like any name in a plain font, and kept apart by kind. */
class BadgedNameCacheTest {

	private static final Object FONT = new Object();
	private static final Object LANGUAGE = new Object();

	@AfterEach
	void nobodyHasABadgeAgain() {
		NameBadges.install(player -> null);
	}

	private static NameTagTextCache.Key key(Component text) {
		return new NameTagTextCache.Key(FONT, text, -20f, 0f, -1, false, 0x40000000);
	}

	/** Each call stands for another player, so no text is handed back from an earlier frame. */
	private static Component badgedName(BadgeKind kind) {
		NameBadges.install(player -> kind);
		return NameBadges.onNameTag(UUID.randomUUID(), Component.literal("Jugador"));
	}

	@Test
	void aBadgedNameIsKeptAndFoundAgainWhenBuiltAnew() {
		NameTagTextCache<String> cache = new NameTagTextCache<>();
		cache.beginPass(0, LANGUAGE);
		Component first = badgedName(BadgeKind.DONOR);

		boolean isStored = cache.store(key(first), FormattedBidiReorder.reorder(first, false), "preparado", 0);

		assertThat(isStored).isTrue();
		assertThat(cache.lookup(key(badgedName(BadgeKind.DONOR)), 1)).isEqualTo("preparado");
		assertThat(cache.lookup(key(badgedName(BadgeKind.CONTRIBUTOR)), 1)).isNull();
		assertThat(cache.lookup(key(Component.literal("Jugador")), 1)).isNull();
	}
}
