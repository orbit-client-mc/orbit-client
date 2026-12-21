package me.hazch.pvpclient.brand;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDLPixels;
import org.lwjgl.sdl.SDLSurface;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.sdl.SDL_Surface;

/**
 * The Orbit tile as the window and taskbar icon, in place of Minecraft's, on every system where the game sets its
 * own. Main thread only.
 */
public final class WindowIcon {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Brand");

	/** The base size first (SDL scales from it), then the others for small icons and high-DPI screens. */
	static final int[] SIZES = {32, 16, 24, 48, 64};
	private static final int BYTES_PER_PIXEL = 4;

	private WindowIcon() {
	}

	static String path(int size) {
		return "/assets/pvpclient-brand/icon/icon_" + size + ".png";
	}

	/** @return false when the game should set its own icon instead (an image could not be read or used) */
	public static boolean apply(Window window) {
		List<NativeImage> images = new ArrayList<>(SIZES.length);
		try {
			for (int size : SIZES) {
				images.add(read(path(size)));
			}
			return setIcon(window, images);
		} catch (IOException e) {
			LOGGER.error("Could not load the window icon; keeping the default one", e);
			return false;
		} finally {
			images.forEach(NativeImage::close);
		}
	}

	private static NativeImage read(String path) throws IOException {
		InputStream in = WindowIcon.class.getResourceAsStream(path);
		if (in == null) {
			throw new IOException("Window icon not found: " + path);
		}
		// Closes the stream.
		return NativeImage.read(in);
	}

	/** The pixels stay with the images until the surfaces are destroyed: SDL does not copy them. */
	private static boolean setIcon(Window window, List<NativeImage> images) {
		List<SDL_Surface> surfaces = new ArrayList<>(images.size());
		try {
			for (NativeImage image : images) {
				SDL_Surface surface = SDLSurface.SDL_CreateSurfaceFrom(image.getWidth(), image.getHeight(),
					SDLPixels.SDL_PIXELFORMAT_RGBA32, image.getPixelBytes(), image.getWidth() * BYTES_PER_PIXEL);
				if (surface == null) {
					LOGGER.warn("Could not make the {} px window icon: {}", image.getWidth(), SDLError.SDL_GetError());
					return false;
				}
				surfaces.add(surface);
			}
			SDL_Surface base = surfaces.getFirst();
			for (SDL_Surface alternate : surfaces.subList(1, surfaces.size())) {
				if (!SDLSurface.SDL_AddSurfaceAlternateImage(base, alternate)) {
					LOGGER.warn("Could not add the {} px window icon: {}", alternate.w(), SDLError.SDL_GetError());
				}
			}
			if (!SDLVideo.SDL_SetWindowIcon(window.handle(), base)) {
				LOGGER.warn("Could not set the window icon: {}", SDLError.SDL_GetError());
				return false;
			}
			return true;
		} finally {
			// The window keeps its own copy of the icon.
			surfaces.forEach(SDLSurface::SDL_DestroySurface);
		}
	}
}
