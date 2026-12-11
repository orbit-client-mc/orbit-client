package me.hazch.pvpclient.core.render;

import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.resource.Identifier;

/**
 * The icon some players show beside their name. The module that knows who has one (cosmetics) and the renderer
 * that batches name tags (performance) do not depend on each other; this is where they meet. Without a provider
 * nobody has an icon.
 *
 * <p>A player's renderer draws other labels with the same method as the name (the score below it), so a name tag
 * cannot be told apart there. Whoever draws the name marks it with {@link #beginName} and {@link #endName}.
 */
public final class LabelBadges {

	/** The icon's width and height, in text units. */
	public static final int SIZE = 8;
	/** The room it takes beside the text. */
	public static final int ROOM = SIZE + 1;

	/** Called while drawing, so it must be quick and create nothing. */
	@FunctionalInterface
	public interface Provider {
		/** @return the texture of the player's icon, or null */
		Identifier iconOf(UUID player);
	}

	private static volatile Provider provider = player -> null;
	/** The player whose name is being drawn and their icon. Render thread only. */
	private static Entity namedEntity;
	private static Identifier namedIcon;

	private LabelBadges() {
	}

	public static void install(Provider installed) {
		provider = installed;
	}

	public static Identifier iconOf(UUID player) {
		return provider.iconOf(player);
	}

	public static void beginName(Entity entity) {
		namedIcon = entity instanceof PlayerEntity ? iconOf(entity.getUuid()) : null;
		namedEntity = namedIcon == null ? null : entity;
	}

	public static void endName() {
		namedEntity = null;
		namedIcon = null;
	}

	/** The icon to draw with this label: only for the name of {@code entity}, between begin and end. */
	public static Identifier forName(Entity entity) {
		return entity == namedEntity ? namedIcon : null;
	}
}
