package me.hazch.pvpclient.visual.freelook;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.lang.KeyNames;
import me.hazch.pvpclient.visual.VisualOptions;
import me.hazch.pvpclient.visual.VisualTexts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.client.options.KeyBinding;
import net.ornithemc.osl.keybinds.api.KeybindEvents;
import net.ornithemc.osl.keybinds.api.KeybindRegistry;
import org.lwjgl.input.Keyboard;
import org.taumc.celeritas.impl.render.terrain.CeleritasWorldRenderer;

/**
 * Freelook with Left Alt (rebindable under Controls → "Orbit client"): third person, and the mouse orbits the
 * camera while the player keeps the rotation it had. Only what is drawn reads the freelook angles; the player's
 * yaw and pitch are never written, so movement, aim and what the server receives stay as they were. Updated once
 * per frame from the renderer.
 */
public final class Freelook {

	/** Saved in {@code options.txt} as the binding's id: never changes; shown through {@link KeyNames}. */
	private static final String NAME = KeyNames.register("Freelook", VisualTexts.KEY_FREELOOK);
	/** {@code GameOptions.perspective} with the camera behind the player. */
	private static final int THIRD_PERSON_BACK = 1;
	private static final FreelookState STATE = new FreelookState();

	private static KeyBinding key;
	/** The player freelook started with: a new one (another world or server) ends it. */
	private static LocalClientPlayerEntity owner;
	private static int previousPerspective;

	private Freelook() {
	}

	public static void install() {
		KeybindEvents.REGISTER_KEYBINDS.register(
			() -> key = KeybindRegistry.register(NAME, Keyboard.KEY_LMENU, KeyNames.CATEGORY));
	}

	/** The binding, for the module screen to change it; null until the game registers it. */
	public static KeyBinding binding() {
		return key;
	}

	/** Call once per frame before the mouse turns the camera. */
	public static void frame(Minecraft minecraft) {
		LocalClientPlayerEntity player = minecraft.player;
		// With a screen open the key counts as released: that ends a held freelook, not a toggled one.
		boolean keyDown = key != null && key.isPressed() && minecraft.screen == null;
		FreelookState.Change change = STATE.update(keyDown, isAllowed(minecraft, player),
			ClientConfig.get(VisualOptions.FREELOOK_MODE),
			player == null ? 0.0F : player.yaw, player == null ? 0.0F : player.pitch);
		if (change == FreelookState.Change.STARTED) {
			owner = player;
			previousPerspective = minecraft.options.perspective;
			minecraft.options.perspective = THIRD_PERSON_BACK;
			refreshTerrain();
		} else if (change == FreelookState.Change.STOPPED) {
			owner = null;
			// Any other value was chosen meanwhile (F5, or the game with the head in a wall): that one stays.
			if (minecraft.options.perspective == THIRD_PERSON_BACK) {
				minecraft.options.perspective = previousPerspective;
			}
			refreshTerrain();
		}
	}

	private static boolean isAllowed(Minecraft minecraft, LocalClientPlayerEntity player) {
		if (!ClientConfig.get(VisualOptions.FREELOOK) || minecraft.world == null || player == null
				|| minecraft.getCamera() != player || player.isSleeping()) {
			return false;
		}
		return !STATE.active() || player == owner && minecraft.options.perspective == THIRD_PERSON_BACK;
	}

	/** Takes a mouse movement; false when it should turn the player as usual. */
	public static boolean turn(float yawDelta, float pitchDelta) {
		boolean taken = STATE.turn(yawDelta, pitchDelta, ClientConfig.get(VisualOptions.FREELOOK_INVERT_PITCH));
		if (taken && (yawDelta != 0.0F || pitchDelta != 0.0F)) {
			refreshTerrain();
		}
		return taken;
	}

	/** The yaw to draw with: the freelook camera's, or {@code vanilla} while inactive. */
	public static float yaw(float vanilla) {
		return STATE.active() ? STATE.yaw() : vanilla;
	}

	/** The pitch to draw with: the freelook camera's, or {@code vanilla} while inactive. */
	public static float pitch(float vanilla) {
		return STATE.active() ? STATE.pitch() : vanilla;
	}

	public static boolean active() {
		return STATE.active();
	}

	/**
	 * Celeritas only recomputes the visible terrain when the player moves or turns, and in freelook the player
	 * does neither: without this, what was outside the view stays missing.
	 */
	private static void refreshTerrain() {
		CeleritasWorldRenderer renderer = CeleritasWorldRenderer.instanceNullable();
		if (renderer != null) {
			renderer.scheduleTerrainUpdate();
		}
	}
}
