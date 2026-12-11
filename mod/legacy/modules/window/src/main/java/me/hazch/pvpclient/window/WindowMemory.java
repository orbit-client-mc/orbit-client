package me.hazch.pvpclient.window;

import java.nio.IntBuffer;
import java.nio.file.Path;

import net.fabricmc.loader.api.FabricLoader;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.Display;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.system.MemoryStack;

/**
 * Opens the window as it was when the game was last closed. The size is looked at while the game runs, because a
 * maximized window no longer tells the size it goes back to. Fullscreen is not kept here: the game saves that
 * itself. Only with the SDL window. Main thread only.
 */
public final class WindowMemory {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Window");
	private static final String FILE = "pvpclient-window.json";

	/** Null until {@link #beforeWindow}, and for good without the SDL window. */
	private static WindowState state;

	private WindowMemory() {
	}

	/** The state to create the window with; with nothing saved, the size the game was going to use. */
	public static WindowState beforeWindow(int width, int height) {
		WindowState asRequested = new WindowState(width, height, false);
		if (!BorderlessWindow.supported()) {
			return asRequested;
		}
		state = WindowStateFile.read(file(), LOGGER).orElse(asRequested);
		return state;
	}

	/** Maximizes the new window if it was closed maximized. Not when the game goes fullscreen anyway. */
	public static void afterWindow(boolean startsFullscreen) {
		if (state == null || !state.maximized() || startsFullscreen) {
			return;
		}
		long window = Display.getHandle();
		SDLVideo.SDL_MaximizeWindow(window);
		SDLVideo.SDL_SyncWindow(window);
	}

	/** Saves the window as it is now. Before the window is destroyed. */
	public static void beforeClose() {
		if (state == null || !Display.isCreated()) {
			return;
		}
		look();
		WindowStateFile.write(file(), state, LOGGER);
	}

	/** Notes the size and whether it is maximized. */
	static void look() {
		if (state == null) {
			return;
		}
		long window = Display.getHandle();
		long flags = SDLVideo.SDL_GetWindowFlags(window);
		boolean isTemporary = (flags & (SDLVideo.SDL_WINDOW_MINIMIZED | SDLVideo.SDL_WINDOW_FULLSCREEN
			| SDLVideo.SDL_WINDOW_BORDERLESS)) != 0;
		try (MemoryStack stack = MemoryStack.stackPush()) {
			IntBuffer width = stack.mallocInt(1);
			IntBuffer height = stack.mallocInt(1);
			// The window's own size, which is what creating it takes; Display reports pixels.
			SDLVideo.SDL_GetWindowSize(window, width, height);
			state = state.seen((flags & SDLVideo.SDL_WINDOW_MAXIMIZED) != 0, isTemporary, width.get(0), height.get(0));
		}
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve(FILE);
	}
}
