package me.hazch.pvpclient.pvp.input;

import io.github.moehreag.legacylwjgl3.LegacyLWJGL3;
import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.pvp.LegacyPvpOptions;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.Display;
import org.lwjgl.sdl.SDLHints;

/**
 * Raw mouse motion for whichever window backend legacy-lwjgl3 runs on. SDL3 (its default) already reads raw
 * input in relative mode; the hint decides whether the system pointer speed and acceleration are applied on top.
 * GLFW needs raw motion switched on explicitly. Applied from the client tick whenever the option or the window
 * changes; both calls are main-thread only.
 */
public final class RawInput {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/PvP");
	private static final String SDL_SYSTEM_SCALE = "SDL_MOUSE_RELATIVE_SYSTEM_SCALE";

	private static long appliedWindow;
	private static Boolean appliedRaw;
	private static boolean warned;

	private RawInput() {
	}

	public static void tick() {
		if (!Display.isCreated()) {
			return;
		}
		long window = Display.getHandle();
		boolean raw = ClientConfig.get(LegacyPvpOptions.RAW_INPUT);
		if (window == 0 || (window == appliedWindow && appliedRaw != null && appliedRaw == raw)) {
			return;
		}
		appliedWindow = window;
		appliedRaw = raw;
		if (LegacyLWJGL3.USE_SDL) {
			if (!SDLHints.SDL_SetHint(SDL_SYSTEM_SCALE, raw ? "0" : "1")) {
				warnOnce("SDL refused the relative mouse scale hint");
			}
		} else if (GLFW.glfwRawMouseMotionSupported()) {
			GLFW.glfwSetInputMode(window, GLFW.GLFW_RAW_MOUSE_MOTION, raw ? GLFW.GLFW_TRUE : GLFW.GLFW_FALSE);
		} else if (raw) {
			warnOnce("this system does not support raw mouse motion");
		}
	}

	private static void warnOnce(String reason) {
		if (!warned) {
			warned = true;
			LOGGER.warn("Raw input unavailable: {}", reason);
		}
	}
}
