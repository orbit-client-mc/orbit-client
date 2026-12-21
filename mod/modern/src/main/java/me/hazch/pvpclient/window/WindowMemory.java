package me.hazch.pvpclient.window;

import java.nio.file.Path;

import com.mojang.blaze3d.platform.DisplayData;
import com.mojang.blaze3d.platform.Window;
import net.fabricmc.loader.api.FabricLoader;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.sdl.SDLVideo;

/**
 * Opens the window as it was when the game was last closed, from the same file and format as 1.8.9. The size is
 * looked at while the game runs, because a maximized window no longer tells the size it goes back to. Fullscreen is
 * not kept here: the game saves that itself. Main thread only.
 */
public final class WindowMemory {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Window");
	private static final String FILE = "pvpclient-window.json";
	/**
	 * Minimized, fullscreen or without a frame: none is the size to come back to. The game's own fullscreen on
	 * Windows is a frameless window, not an SDL fullscreen one.
	 */
	private static final long TEMPORARY_FLAGS = SDLVideo.SDL_WINDOW_MINIMIZED | SDLVideo.SDL_WINDOW_FULLSCREEN
		| SDLVideo.SDL_WINDOW_BORDERLESS;

	/** Null until {@link #beforeWindow}. */
	private static WindowState state;

	private WindowMemory() {
	}

	/**
	 * The display to create the window with: the last size, unless the game starts in fullscreen or the player set a
	 * fixed size in {@code options.txt}.
	 */
	public static DisplayData beforeWindow(DisplayData requested, boolean hasFixedSize) {
		WindowState asRequested = new WindowState(requested.width(), requested.height(), false);
		state = WindowStateFile.read(file(), LOGGER).orElse(asRequested);
		if (requested.isFullscreen() || hasFixedSize) {
			return requested;
		}
		return requested.withSize(state.width(), state.height());
	}

	/** Maximizes the window if it was closed maximized. Not when the game goes fullscreen anyway. */
	public static void afterWindow(Window window, boolean startsFullscreen) {
		if (state == null || !state.maximized() || startsFullscreen) {
			return;
		}
		long handle = window.handle();
		SDLVideo.SDL_MaximizeWindow(handle);
		SDLVideo.SDL_SyncWindow(handle);
	}

	/** Saves the window as it is now. Before the window is destroyed. */
	public static void beforeClose(Window window) {
		if (state == null) {
			return;
		}
		look(window);
		WindowStateFile.write(file(), state, LOGGER);
	}

	/** Notes the size and whether it is maximized; once a tick. */
	public static void look(Window window) {
		if (state == null) {
			return;
		}
		long flags = SDLVideo.SDL_GetWindowFlags(window.handle());
		boolean isTemporary = (flags & TEMPORARY_FLAGS) != 0;
		boolean isMaximized = (flags & SDLVideo.SDL_WINDOW_MAXIMIZED) != 0;
		// The window's own size, which is what creating it takes; the framebuffer's may differ on high-DPI screens.
		state = state.seen(isMaximized, isTemporary, window.getScreenWidth(), window.getScreenHeight());
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve(FILE);
	}
}
