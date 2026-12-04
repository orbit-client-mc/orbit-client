package me.hazch.pvpclient.visual.post;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import me.hazch.pvpclient.visual.shaderpack.pipeline.BufferFormat;
import me.hazch.pvpclient.visual.shaderpack.pipeline.BufferSettings;
import me.hazch.pvpclient.visual.shaderpack.pipeline.DrawBuffers;
import me.hazch.pvpclient.visual.shaderpack.pipeline.MipState;
import me.hazch.pvpclient.visual.shaderpack.pipeline.PingPong;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * The colour buffers ({@code colortex0}..{@code colortex7}) of a shader pack, as textures, with one scratch framebuffer
 * that is pointed at whichever of them a pass writes. A buffer that is written has two textures (see
 * {@link PingPong}); one that is only read has one. A buffer nothing uses has none.
 */
final class PackBuffers {

	private static final int COUNT = DrawBuffers.MAX_TARGETS;
	private static final int ATTACHMENT0 = GL30.GL_COLOR_ATTACHMENT0;
	/** The whole screen is drawn again each frame, so a buffer that is not cleared would keep last frame's picture. */
	private static final float[] CLEAR_TRANSPARENT = {0.0F, 0.0F, 0.0F, 0.0F};
	private static final float[] CLEAR_WHITE = {1.0F, 1.0F, 1.0F, 1.0F};
	private static final String MIPMAP_HOOK = "mipmap generations";

	final int width;
	final int height;
	private final int[][] textures = new int[COUNT][2];
	private final BufferSettings settings;
	/**
	 * Which textures have mipmaps that are out of date. Mipmaps are made when a pass is about to read a texture
	 * ({@link #mainForReading}), never after a write, so everything in here that draws into, copies into or clears a texture of a
	 * buffer must say so. The only place a colour buffer is bound for a program to sample is {@code PackRuntime.bindSamplers}:
	 * the programs of the geometry get a shadow map or a stand-in, and the effects of {@code Quad} have targets of their own.
	 */
	private final MipState mips = new MipState(COUNT);
	private final int framebuffer;
	/** The two framebuffers a buffer's history is copied between; made when the first one is needed. */
	private int historyRead;
	private int historyDraw;
	private int attached;
	/** The framebuffer the world is drawn into when the pack has geometry programs; 0 when it has none. */
	private int gbufferFramebuffer;
	private int depthTexture;
	/** The depth of the world as it was when the opaque geometry was done (before water): {@code depthtex1}. */
	private DepthTarget opaqueDepth;
	private boolean opaqueDepthReady;

	private PackBuffers(int width, int height, int framebuffer, BufferSettings settings) {
		this.width = width;
		this.height = height;
		this.framebuffer = framebuffer;
		this.settings = settings;
	}

	/**
	 * Leaves its textures and framebuffers bound; the caller restores the GL state.
	 *
	 * @param gbuffers whether to also make the framebuffer the world is drawn into: every colour buffer that exists, as an
	 *                 attachment of its own number, and a depth texture
	 */
	static PackBuffers create(int width, int height, boolean[] written, boolean[] read, boolean gbuffers, BufferSettings settings) {
		PackBuffers buffers = new PackBuffers(width, height, GL30.glGenFramebuffers(), settings);
		try {
			for (int buffer = 0; buffer < COUNT; buffer++) {
				// colortex0 always holds the picture of the game, so it always exists.
				int slots = written[buffer] || buffer == 0 ? 2 : read[buffer] ? 1 : 0;
				for (int slot = 0; slot < slots; slot++) {
					buffers.textures[buffer][slot] = createTexture(width, height, settings.format(buffer), settings.mipmaps(buffer));
				}
			}
			if (gbuffers) {
				buffers.createGbuffers();
			}
		} catch (RuntimeException e) {
			// The caller never gets the buffers to delete: what was made so far (a lot of video memory) goes now.
			buffers.delete();
			throw e;
		}
		return buffers;
	}

	private void createGbuffers() {
		opaqueDepth = DepthTarget.create(width, height);
		depthTexture = GL11.glGenTextures();
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, depthTexture);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
		GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL14.GL_DEPTH_COMPONENT24, width, height, 0, GL11.GL_DEPTH_COMPONENT,
			GL11.GL_FLOAT, (java.nio.FloatBuffer) null);
		gbufferFramebuffer = GL30.glGenFramebuffers();
		GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, gbufferFramebuffer);
		for (int buffer = 0; buffer < COUNT; buffer++) {
			if (has(buffer)) {
				GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, ATTACHMENT0 + buffer, GL11.GL_TEXTURE_2D, textures[buffer][0], 0);
			}
		}
		GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, depthTexture, 0);
		GL20.glDrawBuffers(new int[] {ATTACHMENT0});
		checkComplete();
	}

	/** Whether the world can be drawn into this set of buffers. */
	boolean hasGbuffers() {
		return gbufferFramebuffer != 0;
	}

	/** The framebuffer the world is drawn into ({@link #hasGbuffers()} must be true). */
	int gbufferFramebuffer() {
		return gbufferFramebuffer;
	}

	/**
	 * Binds the world framebuffer for a new frame with only colortex0 drawn to, which is what the game's own drawing
	 * (sky, entities, particles) needs, and puts every other buffer to its clear colour. colortex0 and the depth are
	 * cleared by the game itself right after, with the colour of the sky.
	 */
	void beginGbuffers() {
		opaqueDepthReady = false;
		// The game draws into this framebuffer from here on, by paths this class does not see (the state it restores, the stages).
		mips.writtenAll(0);
		GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, gbufferFramebuffer);
		for (int buffer = 1; buffer < COUNT; buffer++) {
			if (has(buffer) && settings.clears(buffer)) {
				GL20.glDrawBuffers(new int[] {ATTACHMENT0 + buffer});
				GL30.glClearBufferfv(GL11.GL_COLOR, 0, clearColor(buffer));
			}
		}
		resetDrawBuffers();
	}

	/**
	 * The depth the world is being drawn with: a program may read it only when it does not draw into the world's framebuffer
	 * (the passes between the geometry draws, which write the scratch framebuffer).
	 */
	int worldDepthTexture() {
		return depthTexture;
	}

	/** Keeps the depth drawn so far, which is the opaque world when the translucent geometry is about to start. Binds framebuffers. */
	void copyOpaqueDepth() {
		opaqueDepth.copyFrom(gbufferFramebuffer);
		opaqueDepthReady = true;
	}

	/** The opaque world's depth of this frame, or 0 when it has not been kept (yet). Safe to read while the world is drawn. */
	int opaqueDepthTexture() {
		return opaqueDepthReady ? opaqueDepth.texture : 0;
	}

	/**
	 * Puts back where the world's framebuffer draws every buffer that the passes run in the middle of the world left in the
	 * other texture of its pair: the geometry drawn next, and the passes after the world, start from the first textures.
	 * Every buffer is copied, the ones the pack clears and colortex0 as well: what the passes made is what the world now is.
	 */
	void returnToWorld(PingPong state) {
		for (int buffer = 0; buffer < COUNT; buffer++) {
			if (has(buffer) && state.mainSlot(buffer) != 0) {
				copyTexture(textures[buffer][state.mainSlot(buffer)], textures[buffer][0]);
			}
		}
		// The world is drawn into these textures next: their mipmaps are made when a pass reads them, after that drawing.
		mips.writtenAll(0);
	}

	/**
	 * Points {@code gl_FragData[i]} of the program about to draw at colortex{@code slots[i]}, or nowhere for a slot that is
	 * {@link DrawBuffers#SKIPPED}. Every buffer is attached under its own number, so this only changes the draw buffers.
	 */
	void useDrawBuffers(int[] slots) {
		int[] drawBuffers = new int[slots.length];
		for (int i = 0; i < slots.length; i++) {
			boolean drawn = slots[i] != DrawBuffers.SKIPPED && has(slots[i]);
			drawBuffers[i] = drawn ? ATTACHMENT0 + slots[i] : GL11.GL_NONE;
			if (drawn) {
				mips.written(slots[i], 0);
			}
		}
		GL20.glDrawBuffers(drawBuffers);
	}

	/** Back to colortex0 alone, for the game's own drawing. */
	void resetDrawBuffers() {
		mips.written(0, 0);
		GL20.glDrawBuffers(new int[] {ATTACHMENT0});
	}

	/** Copies colortex0 of the world into {@code destination}, for a frame where the pack gave up after the world was drawn. */
	void blitWorldTo(int destination) {
		GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, gbufferFramebuffer);
		GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, destination);
		GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
	}

	/** What buffer {@code buffer} is cleared to: the colour the pack names, else white for colortex1 and transparent black. */
	private float[] clearColor(int buffer) {
		return settings.clearColor(buffer).orElse(buffer == 1 ? CLEAR_WHITE : CLEAR_TRANSPARENT);
	}

	private static int createTexture(int width, int height, BufferFormat format, boolean mipmaps) {
		int texture = GL11.glGenTextures();
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, mipmaps ? GL11.GL_LINEAR_MIPMAP_LINEAR : GL11.GL_LINEAR);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
		if (format.isFloatingPoint()) {
			GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, format.glInternalFormat(), width, height, 0, GL11.GL_RGBA, GL11.GL_FLOAT,
				(FloatBuffer) null);
		} else {
			GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, format.glInternalFormat(), width, height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE,
				(ByteBuffer) null);
		}
		if (mipmaps) {
			// A texture asked to be sampled through its mipmaps reads as black until they exist.
			GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
		}
		return texture;
	}

	boolean hasSize(int width, int height) {
		return this.width == width && this.height == height;
	}

	boolean has(int buffer) {
		return buffer >= 0 && buffer < COUNT && textures[buffer][0] != 0;
	}

	/** The texture of {@code buffer} that a pass reads; the first one for a buffer that is only read. */
	int main(int buffer, PingPong state) {
		return textures[buffer][state.mainSlot(buffer)];
	}

	/** Copies the picture of {@code source} (a framebuffer) into colortex0, which every frame starts from. */
	void copyScene(int source) {
		mips.written(0, 0);
		attachOnly(textures[0][0]);
		GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, source);
		GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
	}

	/** Copies the colortex0 that the passes ended with into {@code destination}, for a pack with no final program. */
	void showColor0(int destination, PingPong state) {
		attachOnly(main(0, state));
		GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, destination);
		GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
	}

	/** Puts every buffer but colortex0 that the pack clears back to its clear colour: white for colortex1, transparent black for the rest. */
	void clearUnused() {
		for (int buffer = 1; buffer < COUNT; buffer++) {
			if (has(buffer) && settings.clears(buffer)) {
				attachOnly(textures[buffer][0]);
				mips.written(buffer, 0);
				GL30.glClearBufferfv(GL11.GL_COLOR, 0, clearColor(buffer));
			}
		}
	}

	/**
	 * The texture of {@code buffer} that a pass is about to read, with its mipmaps made if the pack asked for them on that buffer
	 * and something wrote the texture since. Binds the texture on the active unit, which the caller then binds again.
	 */
	int mainForReading(int buffer, PingPong state) {
		int slot = state.mainSlot(buffer);
		int texture = textures[buffer][slot];
		if (settings.mipmaps(buffer) && mips.takeIfStale(buffer, slot)) {
			long started = GpuTimers.hookStart();
			GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
			GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
			GpuTimers.hookEnd(MIPMAP_HOOK, started);
		}
		return texture;
	}

	/**
	 * A buffer the pack does not clear keeps its picture for the next frame (the history of temporal anti-aliasing). The
	 * world's drawing and the first pass read the first texture of each buffer, so the one the last pass wrote is copied there.
	 */
	void keepHistory(PingPong state) {
		for (int buffer = 1; buffer < COUNT; buffer++) {
			if (has(buffer) && !settings.clears(buffer) && state.mainSlot(buffer) != 0) {
				copyTexture(textures[buffer][state.mainSlot(buffer)], textures[buffer][0]);
				mips.written(buffer, 0);
			}
		}
	}

	private void copyTexture(int from, int to) {
		if (historyRead == 0) {
			historyRead = GL30.glGenFramebuffers();
			historyDraw = GL30.glGenFramebuffers();
		}
		GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, historyRead);
		GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, ATTACHMENT0, GL11.GL_TEXTURE_2D, from, 0);
		GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, historyDraw);
		GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, ATTACHMENT0, GL11.GL_TEXTURE_2D, to, 0);
		GL11.glReadBuffer(ATTACHMENT0);
		GL20.glDrawBuffers(new int[] {ATTACHMENT0});
		GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
	}

	/**
	 * Makes the slots the draw buffers: {@code gl_FragData[i]} goes to the alternate texture of {@code slots[i]}, or
	 * nowhere for a slot that is {@link DrawBuffers#SKIPPED}, so the outputs after it still go where the shader meant.
	 */
	void bindForWriting(int[] slots, PingPong state) {
		GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
		int[] drawBuffers = new int[slots.length];
		for (int i = 0; i < slots.length; i++) {
			if (slots[i] == DrawBuffers.SKIPPED) {
				GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, ATTACHMENT0 + i, GL11.GL_TEXTURE_2D, 0, 0);
				drawBuffers[i] = GL11.GL_NONE;
				continue;
			}
			int texture = textures[slots[i]][state.altSlot(slots[i])];
			mips.written(slots[i], state.altSlot(slots[i]));
			GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, ATTACHMENT0 + i, GL11.GL_TEXTURE_2D, texture, 0);
			drawBuffers[i] = ATTACHMENT0 + i;
		}
		detachFrom(slots.length);
		attached = slots.length;
		GL20.glDrawBuffers(drawBuffers);
		checkComplete();
	}

	/** Binds the scratch framebuffer with only {@code texture} attached, as the single thing drawn to. */
	private void attachOnly(int texture) {
		GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
		GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0);
		detachFrom(1);
		attached = 1;
		GL20.glDrawBuffers(new int[] {ATTACHMENT0});
		checkComplete();
	}

	/** Takes off the attachments from {@code first} up that an earlier, wider pass left. */
	private void detachFrom(int first) {
		for (int i = first; i < attached; i++) {
			GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, ATTACHMENT0 + i, GL11.GL_TEXTURE_2D, 0, 0);
		}
	}

	private void checkComplete() {
		int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
		if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
			throw new IllegalStateException("Shader pack framebuffer incomplete: 0x" + Integer.toHexString(status));
		}
	}

	void delete() {
		for (int[] pair : textures) {
			for (int texture : pair) {
				if (texture != 0) {
					GL11.glDeleteTextures(texture);
				}
			}
		}
		GL30.glDeleteFramebuffers(framebuffer);
		if (historyRead != 0) {
			GL30.glDeleteFramebuffers(historyRead);
			GL30.glDeleteFramebuffers(historyDraw);
		}
		if (gbufferFramebuffer != 0) {
			GL30.glDeleteFramebuffers(gbufferFramebuffer);
			GL11.glDeleteTextures(depthTexture);
		}
		if (opaqueDepth != null) {
			opaqueDepth.delete();
		}
	}
}
