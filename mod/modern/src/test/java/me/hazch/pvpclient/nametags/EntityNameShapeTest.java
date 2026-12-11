package me.hazch.pvpclient.nametags;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityTypes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * An entity's name carries a hover event, a click event and an insertion, all built again on every
 * frame. If any of them were compared by identity, the cache would never hit in the game.
 */
class EntityNameShapeTest {
	private static final Object FONT = new Object();

	@BeforeAll
	static void bootstrapRegistries() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/**
	 * The shape of an entity name, new objects included: the click event a player adds, and the hover and
	 * insertion of any entity. A real player's insertion is the profile name instead of the id.
	 */
	static MutableComponent displayName(UUID uuid, String name) {
		return Component.empty()
				.append(Component.literal("[MVP] ").withStyle(ChatFormatting.AQUA))
				.append(Component.literal(new String(name)))
				.withStyle(style -> style
						.withClickEvent(new ClickEvent.SuggestCommand("/tell " + name + " "))
						.withHoverEvent(new HoverEvent.ShowEntity(new HoverEvent.EntityTooltipInfo(EntityTypes.PLAYER,
								new UUID(uuid.getMostSignificantBits(), uuid.getLeastSignificantBits()),
								Component.literal(new String(name)))))
						.withInsertion(uuid.toString()));
	}

	private static NameTagTextCache.Key key(Component text) {
		return new NameTagTextCache.Key(FONT, text, -20f, 0f, -1, false, 0x40000000);
	}

	@Test
	void aRebuiltEntityNameHits() {
		NameTagTextCache<String> cache = new NameTagTextCache<>();
		UUID uuid = UUID.randomUUID();
		Component first = displayName(uuid, "Jugador");

		boolean stored = cache.store(key(first), first.getVisualOrderText(), "preparado", 0);

		assertThat(stored).isTrue();
		assertThat(cache.lookup(key(displayName(uuid, "Jugador")), 1)).isEqualTo("preparado");
		assertThat(cache.lookup(key(displayName(uuid, "Otro")), 1)).isNull();
	}

	@Test
	void rebuiltEntityNamesAreEqualAndHashTheSame() {
		UUID uuid = UUID.randomUUID();

		NameTagTextCache.Key first = key(displayName(uuid, "Jugador"));
		NameTagTextCache.Key second = key(displayName(uuid, "Jugador"));

		assertThat(second).isEqualTo(first).hasSameHashCodeAs(first);
	}

	/**
	 * Walking hover and click events was most of the cost of finding a name. They are left out of the hash
	 * and still decide equality.
	 */
	@Test
	void eventsDecideEqualityWithoutBeingHashed() {
		UUID uuid = UUID.randomUUID();
		MutableComponent name = displayName(uuid, "Jugador");
		MutableComponent otherClick = displayName(uuid, "Jugador")
				.withStyle(style -> style.withClickEvent(new ClickEvent.SuggestCommand("/otro")));
		MutableComponent otherHover = displayName(uuid, "Jugador")
				.withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(Component.literal("otra ficha"))));

		assertThat(key(otherClick)).isNotEqualTo(key(name)).hasSameHashCodeAs(key(name));
		assertThat(key(otherHover)).isNotEqualTo(key(name)).hasSameHashCodeAs(key(name));
	}

	/** The game compares colours by value only, so a named colour and the same raw one are one colour. */
	@Test
	void aNamedColorAndTheSameRawColorAreEqualAndHashTheSame() {
		NameTagTextCache.Key named = key(Component.literal("uno").withStyle(ChatFormatting.RED));
		NameTagTextCache.Key raw = key(Component.literal("uno").withStyle(style -> style.withColor(0xFF5555)));

		assertThat(raw).isEqualTo(named).hasSameHashCodeAs(named);
	}

	@Test
	void rebuiltTranslationsWithArgumentsAreEqualAndHashTheSame() {
		Supplier<Component> message = () -> Component.translatable("death.attack.player", new String("uno"),
				Component.literal("dos"));

		NameTagTextCache.Key first = key(message.get());
		NameTagTextCache.Key second = key(message.get());

		assertThat(second).isEqualTo(first).hasSameHashCodeAs(first);
	}

	/** Holograms often repeat a line: only the entity's id, kept in the insertion, tells them apart. */
	@Test
	void theSameTextOnTwoEntitiesHashesDifferently() {
		NameTagTextCache.Key first = key(displayName(new UUID(1, 2), "CLIC AQUI"));
		NameTagTextCache.Key second = key(displayName(new UUID(3, 4), "CLIC AQUI"));

		assertThat(first.hashCode()).isNotEqualTo(second.hashCode());
	}

	@Test
	void differentTextColorOrTranslationHashesDifferently() {
		int plain = key(Component.literal("uno")).hashCode();

		assertThat(key(Component.literal("dos")).hashCode()).isNotEqualTo(plain);
		assertThat(key(Component.literal("uno").withStyle(ChatFormatting.RED)).hashCode()).isNotEqualTo(plain);
		assertThat(key(Component.empty().append("uno")).hashCode())
				.isNotEqualTo(key(Component.empty().append("dos")).hashCode());
		assertThat(key(Component.translatable("entity.minecraft.zombie")).hashCode())
				.isNotEqualTo(key(Component.translatable("entity.minecraft.pig")).hashCode());
	}
}
