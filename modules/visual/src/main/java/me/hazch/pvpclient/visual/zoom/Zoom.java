package me.hazch.pvpclient.visual.zoom;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.lang.KeyNames;
import me.hazch.pvpclient.core.module.FeatureKeys;
import me.hazch.pvpclient.visual.VisualOptions;
import me.hazch.pvpclient.visual.VisualTexts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.KeyBinding;
import net.ornithemc.osl.keybinds.api.KeybindEvents;
import net.ornithemc.osl.keybinds.api.KeybindRegistry;
import org.lwjgl.input.Keyboard;

/**
 * Zoom while C (rebindable under Controls → "Orbit client") is held, while playing. Updated once per frame from
 * the renderer; the FOV, mouse speed and wheel hooks read it.
 */
public final class Zoom {

	/** Saved in {@code options.txt} as the binding's id: never changes; shown through {@link KeyNames}. */
	private static final String NAME = KeyNames.register("Zoom", VisualTexts.KEY_ZOOM);
	private static final ZoomState STATE = new ZoomState();

	private static KeyBinding key;
	/** Cinematic camera was switched on by the zoom and must be switched off again. */
	private static boolean cinematicByZoom;

	private Zoom() {
	}

	public static void install() {
		KeybindEvents.REGISTER_KEYBINDS.register(
			() -> key = KeybindRegistry.register(NAME, Keyboard.KEY_C, KeyNames.CATEGORY));
	}

	/** Name of the bound key, for the module card. */
	public static String keyName() {
		return FeatureKeys.name(key);
	}

	/** The binding, for the module screen to change it; null until the game registers it. */
	public static KeyBinding binding() {
		return key;
	}

	/** Call once per frame before the world is drawn. */
	public static void frame(Minecraft minecraft) {
		boolean held = key != null && key.isPressed() && minecraft.screen == null && minecraft.player != null;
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
