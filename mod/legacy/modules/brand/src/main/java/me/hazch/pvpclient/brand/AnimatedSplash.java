package me.hazch.pvpclient.brand;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.Locale;

import io.github.moehreag.legacylwjgl3.LegacyLWJGL3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDLEvents;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.windows.User32;

/**
 * The loading screen: the Orbit mark turning (so the moon orbits the ring) over the brand's dark ground, drawn by
 * its own thread at the screen's refresh rate while the main thread loads textures, models and sounds.
 *
 * <p>The thread draws with a second OpenGL context on the game's window. The main thread keeps its own context and
 * never draws to the window until loading ends, so the two never fight over a frame. The splash thread uses raw GL
 * only: Minecraft's {@code GlStateManager} and {@code Tesselator} are not thread-safe.
 *
 * <p>Windows only, where making a context current and swapping work from any thread. Anywhere else, or when any
 * step fails, Minecraft's static screen (with {@link SplashBadge}) shows instead. {@code -Dorbit.animatedSplash=false}
 * turns it off.
 */
public final class AnimatedSplash {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Brand");

	static final String MARK_TEXTURE = "/assets/pvpclient-brand/textures/splash_mark.png";
	static final String WORDMARK_TEXTURE = "/assets/pvpclient-brand/textures/splash_wordmark.png";

	/** #09090B, the brand's ink. */
	private static final float GROUND = 9 / 255.0F;
	private static final float GROUND_BLUE = 11 / 255.0F;
	private static final long JOIN_TIMEOUT_MS = 2_000;
	/** When the driver does not wait for vsync, the thread still sleeps to about 120 frames a second. */
	private static final long MIN_FRAME_NANOS = 8_000_000L;
	/** How often the loading main thread reads the window's messages, so Windows never calls it "not responding". */
	private static final long PUMP_INTERVAL_NANOS = 50_000_000L;

	/** Main thread only. */
	private static AnimatedSplash running;
	private static Thread mainThread;
	private static long lastPump;
	private static int pumps;
	private static long longestPumpGap;

	private final long window;
	private final long mainContext;
	private final long context;
	/** Framebuffer size: read by the main thread when it pumps messages, used by the splash thread. */
	private volatile int width;
	private volatile int height;
	private final BufferedImage mark;
	private final BufferedImage wordmark;
	private final Thread thread;
	private volatile boolean stopRequested;

	private AnimatedSplash(long window, long mainContext, long context, int width, int height, BufferedImage mark,
		BufferedImage wordmark) {
		this.window = window;
		this.mainContext = mainContext;
		this.context = context;
		this.width = width;
		this.height = height;
		this.mark = mark;
		this.wordmark = wordmark;
		this.thread = new Thread(this::run, "Orbit loading screen");
		this.thread.setDaemon(true);
	}

	/**
	 * Starts the animation. Main thread, with the game's context current.
	 *
	 * @return false when Minecraft's static screen should show instead
	 */
	public static boolean start() {
		if (running != null || !isEnabled()) {
			return running != null;
		}
		BufferedImage mark;
		BufferedImage wordmark;
		try {
			mark = BrandImages.read(MARK_TEXTURE);
			wordmark = BrandImages.read(WORDMARK_TEXTURE);
		} catch (IOException e) {
			LOGGER.warn("Could not load the loading screen images; showing the static one", e);
			return false;
		}
		long window = Display.getHandle();
		long mainContext = SDLVideo.SDL_GL_GetCurrentContext();
		if (mainContext == 0) {
			return false;
		}
		SDLVideo.SDL_GL_SetAttribute(SDLVideo.SDL_GL_SHARE_WITH_CURRENT_CONTEXT, 1);
		long context = SDLVideo.SDL_GL_CreateContext(window);
		SDLVideo.SDL_GL_SetAttribute(SDLVideo.SDL_GL_SHARE_WITH_CURRENT_CONTEXT, 0);
		// Creating a context makes it current here; the main thread keeps loading with its own.
		if (!SDLVideo.SDL_GL_MakeCurrent(window, mainContext)) {
			LOGGER.error("Could not restore the game's OpenGL context: {}", SDLError.SDL_GetError());
			throw new IllegalStateException("OpenGL context lost while starting the loading screen");
		}
		if (context == 0) {
			LOGGER.warn("Could not make the loading screen's OpenGL context ({}); showing the static one",
				SDLError.SDL_GetError());
			return false;
		}
		int width;
		int height;
		try (MemoryStack stack = MemoryStack.stackPush()) {
			IntBuffer w = stack.mallocInt(1);
			IntBuffer h = stack.mallocInt(1);
			SDLVideo.SDL_GetWindowSizeInPixels(window, w, h);
			width = Math.max(1, w.get(0));
			height = Math.max(1, h.get(0));
		}
		// The main thread reads no window messages while it loads; without this Windows would swap the window for a
		// frozen "not responding" copy after five seconds and hide the animation.
		disableWindowsGhosting();
		running = new AnimatedSplash(window, mainContext, context, width, height, mark, wordmark);
		mainThread = Thread.currentThread();
		lastPump = System.nanoTime();
		running.thread.start();
		LOGGER.info("Animated loading screen started ({}x{})", width, height);
		return true;
	}

	/** Stops the animation before the game draws its first frame. Main thread; safe to call more than once. */
	public static void stop() {
		AnimatedSplash splash = running;
		if (splash == null) {
			return;
		}
		running = null;
		long sinceLastPump = System.nanoTime() - lastPump;
		LOGGER.info("Loading read window messages {} times; longest wait {} ms, {} ms before the end", pumps,
			Math.max(longestPumpGap, sinceLastPump) / 1_000_000L, sinceLastPump / 1_000_000L);
		splash.stopRequested = true;
		try {
			splash.thread.join(JOIN_TIMEOUT_MS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		if (splash.thread.isAlive()) {
			// Destroying a context still current on another thread is undefined; leak it instead.
			LOGGER.warn("The loading screen did not stop in time; leaving its OpenGL context");
			return;
		}
		SDLVideo.SDL_GL_DestroyContext(splash.context);
		SDLVideo.SDL_GL_MakeCurrent(splash.window, splash.mainContext);
	}

	/**
	 * Reads the window's pending messages, at most every 50 ms, while the animation runs. Called from code the main
	 * thread runs over and over while loading (startup steps, every file it reads, every model it bakes); without it the window cannot be moved and
	 * Windows marks it as not responding.
	 */
	public static void pumpWindowMessages() {
		AnimatedSplash splash = running;
		if (splash == null || Thread.currentThread() != mainThread) {
			return;
		}
		long now = System.nanoTime();
		if (now - lastPump < PUMP_INTERVAL_NANOS) {
			return;
		}
		longestPumpGap = Math.max(longestPumpGap, now - lastPump);
		lastPump = now;
		pumps++;
		SDLEvents.SDL_PumpEvents();
		try (MemoryStack stack = MemoryStack.stackPush()) {
			IntBuffer w = stack.mallocInt(1);
			IntBuffer h = stack.mallocInt(1);
			if (SDLVideo.SDL_GetWindowSizeInPixels(splash.window, w, h) && w.get(0) > 0 && h.get(0) > 0) {
				splash.width = w.get(0);
				splash.height = h.get(0);
			}
		}
	}

	private static boolean isEnabled() {
		return LegacyLWJGL3.USE_SDL
			&& System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows")
			&& Boolean.parseBoolean(System.getProperty("orbit.animatedSplash", "true"));
	}

	private static void disableWindowsGhosting() {
		long function = User32.getLibrary().getFunctionAddress("DisableProcessWindowsGhosting");
		if (function != 0) {
			JNI.callV(function);
		}
	}

	private void run() {
		if (!SDLVideo.SDL_GL_MakeCurrent(window, context)) {
			LOGGER.warn("The loading screen could not use its OpenGL context: {}", SDLError.SDL_GetError());
			return;
		}
		int markTexture = 0;
		int wordmarkTexture = 0;
		boolean hasGl = false;
		long began = System.nanoTime();
		int frames = 0;
		long longestGap = 0;
		try {
			GL.createCapabilities();
			hasGl = true;
			SDLVideo.SDL_GL_SetSwapInterval(1);
			markTexture = upload(mark);
			wordmarkTexture = upload(wordmark);
			long started = System.nanoTime();
			long lastSwap = started;
			while (!stopRequested) {
				long frameStart = System.nanoTime();
				int frameWidth = width;
				int frameHeight = height;
				SplashLayout layout = SplashLayout.of(frameWidth, frameHeight, wordmark.getWidth(), wordmark.getHeight());
				drawFrame(layout, frameWidth, frameHeight, markTexture, wordmarkTexture, frameStart - started);
				SDLVideo.SDL_GL_SwapWindow(window);
				long swapped = System.nanoTime();
				frames++;
				longestGap = Math.max(longestGap, swapped - lastSwap);
				lastSwap = swapped;
				long spare = MIN_FRAME_NANOS - (System.nanoTime() - frameStart);
				if (spare > 0) {
					Thread.sleep(spare / 1_000_000L, (int) (spare % 1_000_000L));
				}
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (RuntimeException e) {
			LOGGER.error("The loading screen animation stopped", e);
		} finally {
			if (hasGl) {
				GL11.glDeleteTextures(markTexture);
				GL11.glDeleteTextures(wordmarkTexture);
				GL11.glFinish();
				GL.setCapabilities(null);
			}
			SDLVideo.SDL_GL_MakeCurrent(window, 0);
			LOGGER.info("Loading screen drew {} frames in {} ms; longest gap between frames {} ms", frames,
				(System.nanoTime() - began) / 1_000_000L, longestGap / 1_000_000L);
		}
	}

	private static void drawFrame(SplashLayout layout, int width, int height, int markTexture, int wordmarkTexture,
		long elapsed) {
		GL11.glViewport(0, 0, width, height);
		GL11.glClearColor(GROUND, GROUND, GROUND_BLUE, 1.0F);
		GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
		GL11.glMatrixMode(GL11.GL_PROJECTION);
		GL11.glLoadIdentity();
		GL11.glOrtho(0, width, height, 0, -1, 1);
		GL11.glMatrixMode(GL11.GL_MODELVIEW);
		GL11.glLoadIdentity();
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, SplashLayout.alpha(elapsed));

		GL11.glPushMatrix();
		GL11.glTranslated(layout.markCentreX(), layout.markCentreY(), 0);
		GL11.glRotated(SplashLayout.angle(elapsed), 0, 0, 1);
		double half = layout.markSize() / 2;
		quad(markTexture, -half, -half, half, half);
		GL11.glPopMatrix();

		quad(wordmarkTexture, layout.wordmarkX(), layout.wordmarkY(), layout.wordmarkX() + layout.wordmarkWidth(),
			layout.wordmarkY() + layout.wordmarkHeight());
	}

	private static void quad(int texture, double x0, double y0, double x1, double y1) {
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
		GL11.glBegin(GL11.GL_QUADS);
		GL11.glTexCoord2f(0, 0);
		GL11.glVertex2d(x0, y0);
		GL11.glTexCoord2f(0, 1);
		GL11.glVertex2d(x0, y1);
		GL11.glTexCoord2f(1, 1);
		GL11.glVertex2d(x1, y1);
		GL11.glTexCoord2f(1, 0);
		GL11.glVertex2d(x1, y0);
		GL11.glEnd();
	}

	/** Trilinear, so the 256 px mark stays smooth however small the screen draws it. */
	private static int upload(BufferedImage image) {
		ByteBuffer pixels = BrandImages.rgba(image);
		int texture = GL11.glGenTextures();
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL30.GL_CLAMP_TO_EDGE);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL30.GL_CLAMP_TO_EDGE);
		GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
		GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, image.getWidth(), image.getHeight(), 0, GL11.GL_RGBA,
			GL11.GL_UNSIGNED_BYTE, pixels);
		GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
		return texture;
	}
}
