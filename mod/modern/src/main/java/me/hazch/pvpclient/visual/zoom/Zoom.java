package me.hazch.pvpclient.visual.zoom;

import com.mojang.blaze3d.platform.InputConstants;
import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.module.FeatureKeys;
import me.hazch.pvpclient.visual.VisualOptions;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * Zoom while C (rebindable under Controls → "Orbit client") is held, while playing. Updated once per frame before the
 * mouse turns the player; the field of view, mouse speed and wheel hooks read it. The player's own FOV and
 * sensitivity settings are never written: only the values the game computes from them each frame change.
 */
public final class Zoom {

	/** Saved in {@code options.txt} under this name, and named in the game's language files. */
	private static final String NAME = "key.pvpclient.zoom";
	private static final ZoomState STATE = new ZoomState();

	private static KeyMapping key;
	/** Cinematic camera was switched on by the zoom and must be switched off again. */
	private static boolean cinematicByZoom;

	private Zoom() {
	}

	public static void install() {
		key = KeyMappingHelper.registerKeyMapping(new KeyMapping(NAME, InputConstants.KEY_C, FeatureKeys.CATEGORY));
	}

	/** Name of the bound key, for the module card. */
	public static String keyName() {
		return FeatureKeys.name(key);
	}

	/** The binding, for the module screen to change it; null until the module starts. */
	public static KeyMapping binding() {
		return key;
	}

	/** Call once per frame before the mouse turns the player. */
	public static void frame(Minecraft minecraft) {
		boolean held = key != null && key.isDown() && minecraft.gui.screen() == null && minecraft.player != null;
		STATE.update(held, ClientConfig.get(VisualOptions.ZOOM_FACTOR), ClientConfig.get(VisualOptions.ZOOM_SMOOTH),
			System.nanoTime());
		updateCinematic(minecraft, held);
	}

	private static void updateCinematic(Minecraft minecraft, boolean held) {
		boolean wanted = held && ClientConfig.get(VisualOptions.ZOOM_CINEMATIC);
		if (wanted && !cinematicByZoom && !minecraft.options.smoothCamera) {
			minecraft.options.smoothCamera = true;
			cinematicByZoom = true;
		} else if (!wanted && cinematicByZoom) {
			minecraft.options.smoothCamera = false;
			cinematicByZoom = false;
		}
	}

	public static float fovMultiplier() {
		return STATE.fovMultiplier();
	}

	/** Mouse speed multiplier: slower while zoomed so aiming feels the same. */
	public static float sensitivityMultiplier() {
		return ClientConfig.get(VisualOptions.ZOOM_SENSITIVITY) ? STATE.fovMultiplier() : 1.0F;
	}

	/** Takes a wheel movement while zoomed; false when it should scroll the hotbar as usual. */
	public static boolean scroll(int wheel) {
		if (wheel == 0 || !STATE.held() || !ClientConfig.get(VisualOptions.ZOOM_SCROLL)) {
			return false;
		}
		STATE.scroll(Integer.signum(wheel));
		return true;
	}
}
