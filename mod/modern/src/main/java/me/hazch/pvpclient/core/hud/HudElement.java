package me.hazch.pvpclient.core.hud;

import java.util.List;

import me.hazch.pvpclient.core.module.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Something drawn on the in-game HUD that the player can move, scale, hide, add back and configure. Declared by
 * its module through {@code ClientModule#hudElements()}; third-party modules add theirs the same way. Each frame
 * the client calls {@link #update}, then reads the size, draws the {@link #frame} and calls {@link #render} with
 * the pose already moved and scaled to the element's place, so it draws from (0, 0) in GUI pixels. Width and
 * height are the content's, without the frame; zero means there is nothing to show. Render thread only.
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

	/** The box drawn behind the content; {@link HudFrame#NONE} for none. */
	default HudFrame frame() {
		return HudFrame.NONE;
	}

	/** The look it shares with every element (its box, then its text), shown before its own settings. */
	default List<Setting> generalSettings() {
		return frame().settings();
	}

	/** Options of its own (what to show and how), after the general ones. */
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
	void render(Minecraft minecraft, GuiGraphicsExtractor graphics, boolean alignRight);
}
