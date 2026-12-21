package me.hazch.pvpclient.cosmetics.render;

import java.util.UUID;
import java.util.function.Function;

import me.hazch.pvpclient.cosmetics.list.BadgeKind;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

/**
 * The icon beside the name of a player who has a badge, as a character of this client's own font
 * ({@code assets/pvpclient/font/badges.json}) put in front of the name: the game measures, centres and draws it with
 * the name, and the name tag cache keeps the two together like any other text in a plain font. Render thread only.
 */
public final class NameBadges {

	static final FontDescription FONT = new FontDescription.Resource(Identifier.fromNamespaceAndPath("pvpclient", "badges"));
	private static final String DONOR_GLYPH = "\uE000";
	private static final String CONTRIBUTOR_GLYPH = "\uE001";
	/** Hides the shadow drawn under text that has one, as on the player list: the icon has its own edges. */
	private static final int NO_SHADOW = 0;
	/** The icon keeps its own colours whatever the name around it says. */
	private static final Style ICON_STYLE = Style.EMPTY.withFont(FONT)
		.withColor(ChatFormatting.WHITE)
		.withShadowColor(NO_SHADOW)
		.withBold(false)
		.withItalic(false)
		.withUnderlined(false)
		.withStrikethrough(false)
		.withObfuscated(false);

	private static volatile Function<UUID, BadgeKind> provider = player -> null;
	private static final BadgedNames NAME_TAGS = new BadgedNames(NameBadges::kindOf);
	private static final BadgedNames PLAYER_LIST = new BadgedNames(NameBadges::kindOf);

	private NameBadges() {
	}

	/** Who has which badge; null for nobody, also while badges are off. Asked while drawing, so it must be quick. */
	public static void install(Function<UUID, BadgeKind> installed) {
		provider = installed;
	}

	static BadgeKind kindOf(UUID player) {
		return provider.apply(player);
	}

	/** The name tag of {@code player}, with their icon if they have one; otherwise {@code name} itself. */
	public static Component onNameTag(UUID player, Component name) {
		return NAME_TAGS.of(player, name);
	}

	/** The same for their row of the player list. */
	public static Component onPlayerList(UUID player, Component name) {
		return PLAYER_LIST.of(player, name);
	}

	/** A new text with the icon in front of {@code name}, which is left as it is. */
	static Component decorate(Component name, BadgeKind kind) {
		MutableComponent icon = Component.literal(glyphOf(kind)).withStyle(ICON_STYLE);
		return Component.empty().append(icon).append(name);
	}

	private static String glyphOf(BadgeKind kind) {
		return switch (kind) {
			case DONOR -> DONOR_GLYPH;
			case CONTRIBUTOR -> CONTRIBUTOR_GLYPH;
		};
	}
}
