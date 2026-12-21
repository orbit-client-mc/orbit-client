package me.hazch.pvpclient.cosmetics.render;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import me.hazch.pvpclient.cosmetics.list.BadgeKind;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.junit.jupiter.api.Test;

class NameBadgesTest {

	private static final UUID PLAYER = UUID.fromString("00000000-0000-0000-0000-000000000001");

	private final Map<UUID, BadgeKind> kinds = new HashMap<>();
	private final BadgedNames names = new BadgedNames(kinds::get);

	@Test
	void theIconGoesInFrontOfTheNameWhichIsLeftAsItIs() {
		MutableComponent name = Component.literal("Steve").withStyle(ChatFormatting.RED);
		Component before = name.copy();

		Component badged = NameBadges.decorate(name, BadgeKind.DONOR);

		assertThat(name).isEqualTo(before);
		assertThat(badged.getSiblings()).hasSize(2);
		assertThat(badged.getSiblings().get(1)).isSameAs(name);
		assertThat(badged.getString()).isEqualTo("\uE000Steve");
	}

	@Test
	void theIconKeepsItsOwnLookWhateverTheName() {
		Component name = Component.literal("Steve").withStyle(ChatFormatting.RED, ChatFormatting.BOLD,
			ChatFormatting.OBFUSCATED);

		Component icon = NameBadges.decorate(name, BadgeKind.CONTRIBUTOR).getSiblings().getFirst();

		assertThat(icon.getStyle().getFont()).isEqualTo(NameBadges.FONT);
		assertThat(icon.getStyle().getColor().getValue()).isEqualTo(0xFFFFFF);
		assertThat(icon.getStyle().isBold()).isFalse();
		assertThat(icon.getStyle().isObfuscated()).isFalse();
		assertThat(icon.getStyle().getShadowColor()).isZero();
	}

	@Test
	void eachKindHasItsOwnIcon() {
		Component name = Component.literal("Steve");

		assertThat(NameBadges.decorate(name, BadgeKind.DONOR))
			.isNotEqualTo(NameBadges.decorate(name, BadgeKind.CONTRIBUTOR))
			.isNotEqualTo(name);
	}

	@Test
	void aPlayerWithoutBadgeKeepsTheVeryNameGiven() {
		Component name = Component.literal("Steve");

		assertThat(names.of(PLAYER, name)).isSameAs(name);
	}

	@Test
	void anEqualNameInALaterFrameGetsTheSameTextBack() {
		kinds.put(PLAYER, BadgeKind.DONOR);

		Component first = names.of(PLAYER, Component.literal("Steve"));
		Component second = names.of(PLAYER, Component.literal("Steve"));

		assertThat(second).isSameAs(first);
	}

	@Test
	void aChangedNameOrBadgeIsDecoratedAgain() {
		kinds.put(PLAYER, BadgeKind.DONOR);
		Component first = names.of(PLAYER, Component.literal("Steve"));

		Component renamed = names.of(PLAYER, Component.literal("Alex"));
		kinds.put(PLAYER, BadgeKind.CONTRIBUTOR);
		Component promoted = names.of(PLAYER, Component.literal("Alex"));

		assertThat(renamed.getString()).isEqualTo("\uE000Alex");
		assertThat(promoted.getString()).isEqualTo("\uE001Alex");
		assertThat(promoted).isNotSameAs(renamed).isNotEqualTo(first);
	}

	@Test
	void turningBadgesOffGivesThePlainNameBack() {
		kinds.put(PLAYER, BadgeKind.DONOR);
		names.of(PLAYER, Component.literal("Steve"));
		kinds.remove(PLAYER);
		Component name = Component.literal("Steve");

		assertThat(names.of(PLAYER, name)).isSameAs(name);
	}
}
