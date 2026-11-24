package me.hazch.pvpclient.core.hud;

import java.util.List;

import me.hazch.pvpclient.core.module.Setting;
import net.minecraft.client.Minecraft;

/**
 * Something drawn on the in-game HUD that the player can move, scale, hide, add back and configure. Declared by
 * its module through {@code ClientModule#hudElements()}; third-party modules add theirs the same way. Each frame
 * the client calls {@link #update}, then reads the size and calls {@link #render} with the GL matrix already moved
 * and scaled to the element's place, so it draws from (0, 0) in GUI pixels. Render thread only.
 */
public interface HudElement {

	/** Unique within its module; part of the key the layout is saved under. */
	String id();

	/** Shown on its card and in the HUD editor. */
	String name();

	/** One or two short lines for its card. */
	String description();

	/** Where it goes, and whether it shows, before the player changes it. */
	HudPlacement defaultPlacement();

	/** Its own options (colours, what to show), opened from its card or in the HUD editor. */
	default List<Setting> settings() {
		return List.of();
	}

	/**
	 * Refreshes the content for this frame.
	 *
	 * @param preview true in the HUD editor: show sample content when there is nothing live (no effects, no armor)
	 */
	void update(Minecraft minecraft, boolean preview);

	/** Width in GUI pixels at scale 1 for the content of this frame. */
	int width();

	/** Height in GUI pixels at scale 1 for the content of this frame. */
	int height();

	/**
	 * Draws the content of this frame from (0, 0).
	 *
	 * @param alignRight true when the element is anchored on the right, so text lines should end at its right edge
	 */
	void render(Minecraft minecraft, boolean alignRight);
}
