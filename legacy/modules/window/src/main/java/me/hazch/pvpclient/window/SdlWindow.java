package me.hazch.pvpclient.window;

import java.nio.IntBuffer;

import me.hazch.pvpclient.core.log.ThrottledLogger;
import org.apache.logging.log4j.LogManager;
import org.lwjgl.opengl.Display;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.sdl.SDL_Rect;
import org.lwjgl.system.MemoryStack;

/**
 * The game window through SDL3, which legacy-lwjgl3 uses by default. Only call it when that is the backend: SDL
 * given a GLFW handle would crash the game. Main thread only. The game learns about the new size from the
 * window's own resize event.
 */
final class SdlWindow implements BorderlessSwitch.Window {

	private static final ThrottledLogger LOGGER = new ThrottledLogger(LogManager.getLogger("PvPClient/Window"));

	/** The normal window, to go back to. */
	private record Frame(int x, int y, int width, int height, boolean maximized) {
	}

	private Frame saved;

	@Override
	public boolean enterBorderless() {
		long handle = Display.getHandle();
		try (MemoryStack stack = MemoryStack.stackPush()) {
			SDL_Rect bounds = SDL_Rect.malloc(stack);
			if (!SDLVideo.SDL_GetDisplayBounds(SDLVideo.SDL_GetDisplayForWindow(handle), bounds)) {
				LOGGER.warn("bounds", "Could not read the monitor's size; the window keeps its frame");
				return false;
			}
			boolean maximized = (SDLVideo.SDL_GetWindowFlags(handle) & SDLVideo.SDL_WINDOW_MAXIMIZED) != 0;
			if (maximized) {
				// A maximised window ignores new sizes.
				SDLVideo.SDL_RestoreWindow(handle);
				SDLVideo.SDL_SyncWindow(handle);
			}
			IntBuffer first = stack.mallocInt(1);
			IntBuffer second = stack.mallocInt(1);
			SDLVideo.SDL_GetWindowPosition(handle, first, second);
			int x = first.get(0);
			int y = second.get(0);
			SDLVideo.SDL_GetWindowSize(handle, first, second);
			saved = new Frame(x, y, first.get(0), second.get(0), maximized);
			SDLVideo.SDL_SetWindowBordered(handle, false);
			SDLVideo.SDL_SetWindowPosition(handle, bounds.x(), bounds.y());
			SDLVideo.SDL_SetWindowSize(handle, bounds.w(), bounds.h());
			return true;
		}
	}

	@Override
	public void restore() {
		if (saved == null) {
			return;
		}
		long handle = Display.getHandle();
		SDLVideo.SDL_SetWindowBordered(handle, true);
		SDLVideo.SDL_SetWindowSize(handle, saved.width(), saved.height());
		SDLVideo.SDL_SetWindowPosition(handle, saved.x(), saved.y());
		if (saved.maximized()) {
			SDLVideo.SDL_MaximizeWindow(handle);
		}
		SDLVideo.SDL_SyncWindow(handle);
		saved = null;
	}
}
