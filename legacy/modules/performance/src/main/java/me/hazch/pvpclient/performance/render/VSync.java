package me.hazch.pvpclient.performance.render;

import io.github.moehreag.legacylwjgl3.LegacyLWJGL3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.sdl.SDLVideo;

/**
 * Adaptive vsync (swap interval -1): synced while the game keeps up with the monitor, tearing instead of
 * halving the frame rate when it does not. Falls back to normal vsync when the driver does not support it.
 */
public final class VSync {

	private static final int ADAPTIVE = -1;
	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Performance");

	private static boolean loggedResult;

	private VSync() {
	}

	/** @return true when adaptive vsync is now active; false means the caller should enable normal vsync */
	public static boolean tryEnableAdaptive() {
		boolean enabled;
		try {
			enabled = LegacyLWJGL3.USE_SDL ? enableWithSdl() : enableWithGlfw();
		} catch (LinkageError | RuntimeException e) {
			LOGGER.warn("Adaptive vsync unavailable, using normal vsync", e);
			return false;
		}
		if (!loggedResult) {
			loggedResult = true;
			LOGGER.info("Adaptive vsync {}", enabled ? "enabled" : "not supported by the driver, using normal vsync");
		}
		return enabled;
	}

	private static boolean enableWithSdl() {
		return SDLVideo.SDL_GL_GetCurrentContext() != 0 && SDLVideo.SDL_GL_SetSwapInterval(ADAPTIVE);
	}

	private static boolean enableWithGlfw() {
		if (GLFW.glfwGetCurrentContext() == 0) {
			return false;
		}
		boolean supported = GLFW.glfwExtensionSupported("WGL_EXT_swap_control_tear")
			|| GLFW.glfwExtensionSupported("GLX_EXT_swap_control_tear");
		if (supported) {
			GLFW.glfwSwapInterval(ADAPTIVE);
		}
		return supported;
	}
}
