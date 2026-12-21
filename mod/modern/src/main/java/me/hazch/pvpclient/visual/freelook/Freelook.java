package me.hazch.pvpclient.visual.freelook;

import com.mojang.blaze3d.platform.InputConstants;
import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.module.FeatureKeys;
import me.hazch.pvpclient.visual.VisualOptions;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Freelook with Left Alt (rebindable under Controls → "Orbit client"): third person, and the mouse orbits the camera
 * while the player keeps the rotation it had. Only the camera reads the freelook angles; the player's rotation is
 * never written, so movement, aim and what the server receives stay as they were. Updated once per frame before the
 * mouse turns the player.
 */
public final class Freelook {

	/** Saved in {@code options.txt} under this name, and named in the game's language files. */
	private static final String NAME = "key.pvpclient.freelook";
	/** The game's own turn of the player multiplies the pitch movement the other way round from {@link FreelookState}. */
	private static final float GAME_PITCH_SIGN = -1.0F;
	private static final FreelookState STATE = new FreelookState();

	private static KeyMapping key;
	/** The player freelook started with: a new one (another world or server) ends it. */
	private static LocalPlayer owner;
	private static CameraType previousCamera = CameraType.FIRST_PERSON;

	private Freelook() {
	}

	public static void install() {
		key = KeyMappingHelper.registerKeyMapping(new KeyMapping(NAME, InputConstants.KEY_LALT, FeatureKeys.CATEGORY));
	}

	/** The binding, for the module screen to change it; null until the module starts. */
	public static KeyMapping binding() {
		return key;
	}

	/** Call once per frame before the mouse turns the player. */
	public static void frame(Minecraft minecraft) {
		LocalPlayer player = minecraft.player;
		// With a screen open the key counts as released: that ends a held freelook, not a toggled one.
		boolean keyDown = key != null && key.isDown() && minecraft.gui.screen() == null;
		FreelookState.Change change = STATE.update(keyDown, isAllowed(minecraft, player),
			ClientConfig.get(VisualOptions.FREELOOK_MODE),
			player == null ? 0.0F : player.getYRot(), player == null ? 0.0F : player.getXRot());
		if (change == FreelookState.Change.STARTED) {
			owner = player;
			previousCamera = minecraft.options.getCameraType();
			setCamera(minecraft, CameraType.THIRD_PERSON_BACK);
		} else if (change == FreelookState.Change.STOPPED) {
			owner = null;
			// Any other view chosen meanwhile (F5) stays.
			if (minecraft.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
				setCamera(minecraft, previousCamera);
			}
		}
	}

	private static boolean isAllowed(Minecraft minecraft, LocalPlayer player) {
		if (!ClientConfig.get(VisualOptions.FREELOOK) || minecraft.level == null || player == null
				|| minecraft.getCameraEntity() != player || player.isSleeping()) {
			return false;
		}
		return !STATE.active() || player == owner && minecraft.options.getCameraType() == CameraType.THIRD_PERSON_BACK;
	}

	/** As the game's own change of view does, the effect of the viewed entity follows first person in and out. */
	private static void setCamera(Minecraft minecraft, CameraType camera) {
		boolean wasFirstPerson = minecraft.options.getCameraType().isFirstPerson();
		minecraft.options.setCameraType(camera);
		if (wasFirstPerson != camera.isFirstPerson()) {
			minecraft.gameRenderer.checkEntityPostEffect(camera.isFirstPerson() ? minecraft.getCameraEntity() : null);
		}
	}

	/** Takes a mouse movement as the game passes it to the player's turn; false when the player should turn. */
	public static boolean turn(double yawDelta, double pitchDelta) {
		return STATE.turn((float) yawDelta, (float) (pitchDelta * GAME_PITCH_SIGN),
			ClientConfig.get(VisualOptions.FREELOOK_INVERT_PITCH));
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
}
