package me.hazch.pvpclient.nametags;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.resources.language.FormattedBidiReorder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.Test;

/** Uses the real Minecraft text classes: the cache is only safe if their equality covers what gets drawn. */
class NameTagTextCacheTest {
	private static final Object FONT = new Object();
	private static final Object LANGUAGE = new Object();

	private static NameTagTextCache.Key key(Component text) {
		return new NameTagTextCache.Key(FONT, text, -20f, 0f, -1, false, 0x40000000);
	}

	/** A name built from scratch, like the game does on every frame. */
	private static MutableComponent playerName() {
		return Component.empty()
				.append(Component.literal("[MVP] ").withStyle(ChatFormatting.AQUA))
				.append(Component.literal("Jugador").withStyle(ChatFormatting.WHITE));
	}

	private static FormattedCharSequence visualOrder(Component text) {
		return FormattedBidiReorder.reorder(text, false);
	}

	private static String store(NameTagTextCache<String> cache, Component text) {
		return cache.store(key(text), visualOrder(text), "preparado", 0) ? "stored" : "skipped";
	}

	@Test
	void aNameRebuiltFromScratchHitsTheSameEntry() {
		NameTagTextCache<String> cache = new NameTagTextCache<>();
		store(cache, playerName());

		assertThat(cache.lookup(key(playerName()), 1)).isEqualTo("preparado");
	}

	@Test
	void anyDrawingParameterChangesTheKey() {
		Component text = playerName();
		NameTagTextCache.Key base = key(text);

		assertThat(new NameTagTextCache.Key(new Object(), text, -20f, 0f, -1, false, 0x40000000)).isNotEqualTo(base);
		assertThat(new NameTagTextCache.Key(FONT, text, -21f, 0f, -1, false, 0x40000000)).isNotEqualTo(base);
		assertThat(new NameTagTextCache.Key(FONT, text, -20f, -10f, -1, false, 0x40000000)).isNotEqualTo(base);
		assertThat(new NameTagTextCache.Key(FONT, text, -20f, 0f, 0x20FFFFFF, false, 0x40000000)).isNotEqualTo(base);
		assertThat(new NameTagTextCache.Key(FONT, text, -20f, 0f, -1, true, 0x40000000)).isNotEqualTo(base);
		assertThat(new NameTagTextCache.Key(FONT, text, -20f, 0f, -1, false, 0)).isNotEqualTo(base);
	}

	@Test
	void anyVisibleStyleDifferenceChangesTheKey() {
		Style base = Style.EMPTY;
		List<Style> different = List.of(
				base.withColor(0x123456), base.withShadowColor(0xFF00FF00), base.withBold(true), base.withItalic(true),
				base.withUnderlined(true), base.withStrikethrough(true), base.withObfuscated(true),
				base.withFont(new FontDescription.Resource(Identifier.withDefaultNamespace("alt"))));

		NameTagTextCache.Key plain = key(Component.literal("x").withStyle(base));
		for (Style style : different) {
			assertThat(key(Component.literal("x").withStyle(style))).as(style.toString()).isNotEqualTo(plain);
		}
	}

	@Test
	void differentTextOrSiblingOrderChangesTheKey() {
		assertThat(key(Component.literal("Eva"))).isNotEqualTo(key(Component.literal("Ana")));
		assertThat(key(Component.empty().append("b").append("a"))).isNotEqualTo(key(Component.empty().append("a").append("b")));
	}

	@Test
	void obfuscatedStyleIsNeverStored() {
		NameTagTextCache<String> cache = new NameTagTextCache<>();
		Component text = Component.literal("secreto").withStyle(ChatFormatting.OBFUSCATED);

		assertThat(store(cache, text)).isEqualTo("skipped");
		assertThat(cache.lookup(key(text), 1)).isNull();
	}

	@Test
	void obfuscationWrittenAsALegacyCodeInsideTheTextIsNeverStored() {
		NameTagTextCache<String> cache = new NameTagTextCache<>();
		Component text = Component.empty().append(Component.literal("§6Oro §kxx§r fin"));

		assertThat(store(cache, text)).isEqualTo("skipped");
	}

	@Test
	void legacyColourCodesAreStored() {
		NameTagTextCache<String> cache = new NameTagTextCache<>();

		assertThat(store(cache, Component.literal("§6§lPREMIO§r §7(2)"))).isEqualTo("stored");
	}

	@Test
	void translationsWithPlainArgumentsAreStored() {
		NameTagTextCache<String> cache = new NameTagTextCache<>();
		Component text = Component.translatable("entity.minecraft.zombie", "uno", 2, Component.literal("tres"));

		assertThat(store(cache, text)).isEqualTo("stored");
	}

	@Test
	void textThatCanChangeWithoutTheComponentChangingIsNeverStored() {
		NameTagTextCache<String> cache = new NameTagTextCache<>();
		Component keybind = Component.keybind("key.jump");

		assertThat(store(cache, keybind)).isEqualTo("skipped");
		assertThat(store(cache, Component.literal("a").append(keybind))).isEqualTo("skipped");
		assertThat(store(cache, Component.translatable("chat.type.text", keybind))).isEqualTo("skipped");
	}

	@Test
	void aLanguageChangeForgetsEverything() {
		NameTagTextCache<String> cache = new NameTagTextCache<>();
		cache.beginPass(0, LANGUAGE);
		store(cache, playerName());

		cache.beginPass(1, LANGUAGE);
		assertThat(cache.lookup(key(playerName()), 1)).isEqualTo("preparado");

		cache.beginPass(2, new Object());
		assertThat(cache.lookup(key(playerName()), 2)).isNull();
	}

	@Test
	void namesNotDrawnForAWhileAreForgotten() {
		NameTagTextCache<String> cache = new NameTagTextCache<>();
		cache.beginPass(0, LANGUAGE);
		store(cache, playerName());

		cache.beginPass(NameTagTextCache.IDLE_LIMIT_NANOS + 1, LANGUAGE);

		assertThat(cache.size()).isEqualTo(0);
	}

	@Test
	void invalidateAndForgetRemoveEntries() {
		NameTagTextCache<String> cache = new NameTagTextCache<>();
		store(cache, playerName());
		store(cache, Component.literal("otro"));

		cache.forget(key(playerName()));
		assertThat(cache.lookup(key(playerName()), 1)).isNull();
		assertThat(cache.size() == 1).isTrue();

		cache.invalidate();
		assertThat(cache.size() > 0).isFalse();
	}
}
