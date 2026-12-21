package me.hazch.pvpclient.visual.post;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.visual.LegacyVisualOptions;
import me.hazch.pvpclient.visual.bench.Bench;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.pipeline.RenderTarget;
import net.minecraft.client.render.platform.GLX;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLCapabilities;

/**
 * Screen effects applied to the rendered world (hand included) before the HUD and screens are drawn: colour grading, FXAA,
 * sharpening, bloom and motion blur, in that order. The world is copied out of the vanilla framebuffer, run
 * through the enabled passes in our own targets, and copied back. Needs framebuffers (Video Settings → Use VBOs
 * / FBOs on) and OpenGL 3.0; without them, or if a shader fails to build, the effects stay off and say why
 * once in the log.
 */
public final class PostEffects {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Visual");
	private static final String VERTEX = "quad.vsh";

	private static boolean unavailable;
	/** The depth copy failed once: the effects that need it stay off, the others keep working. */
	private static boolean depthUnavailable;
	private static final SsaoPass ssaoPass = new SsaoPass();
	private static final DofPass dofPass = new DofPass();
	private static ShaderProgram grade;
	private static ShaderProgram fxaa;
	private static ShaderProgram sharpen;
	private static ShaderProgram bloomExtract;
	private static ShaderProgram blur;
	private static ShaderProgram bloomCombine;
	private static ShaderProgram motionBlur;

	private static PostTarget first;
	private static PostTarget second;
	private static PostTarget glowA;
	private static PostTarget glowB;
	private static PostTarget historyA;
	private static PostTarget historyB;
	private static boolean historyValid;
	private static long lastFrameNanos = -1;

	private PostEffects() {
	}

	/**
	 * Called right before vanilla clears the depth buffer to draw the hand, with the world fully drawn: copies the
	 * depth for the passes that need it (see {@link SceneDepth}). {@code handClears} says whether that clear happens.
	 */
	public static void captureWorldDepth(Minecraft minecraft, boolean handClears) {
		boolean builtIn = (ClientConfig.get(LegacyVisualOptions.SSAO) || ClientConfig.get(LegacyVisualOptions.DOF)) && !unavailable;
		if (!(builtIn || PackHost.active()) || depthUnavailable || !GLX.useFbo()) {
			return;
		}
		RenderTarget main = minecraft.getRenderTarget();
		if (main == null || main.frameBufferId < 0 || main.depthBufferId < 0 || main.width < 1 || main.height < 1) {
			return;
		}
		GlSnapshot snapshot = GlSnapshot.takeForPasses();
		try {
			SceneDepth.captureWorld(main, PackHost.worldFramebuffer(main), handClears);
		} catch (RuntimeException e) {
			depthUnavailable = true;
			SceneDepth.release();
			LOGGER.error("Ambient occlusion, depth of field and shader packs turned off: the depth could not be copied", e);
		} finally {
			snapshot.restore();
		}
	}

	/** Called after the world is drawn, with the vanilla framebuffer bound, before the HUD. */
	public static void apply(Minecraft minecraft) {
		Bench.frame();
		try {
			// A shader pack may have the world in its own framebuffer: the main one is bound again before anything else.
			PackHost.endWorld(minecraft.getRenderTarget());
			run(minecraft);
		} finally {
			SceneDepth.endFrame();
		}
	}

	/**
	 * The shader pack, if one is chosen, runs first; the built-in effects then work on what it drew.
	 *
	 * @return whether the pack drew this frame
	 */
	private static boolean runPack(Minecraft minecraft) {
		if (!PackHost.active() || !SceneDepth.ready() || !GLX.useFbo() || !GL.getCapabilities().OpenGL30) {
			return false;
		}
		RenderTarget main = minecraft.getRenderTarget();
		if (main == null || main.frameBufferId < 0 || main.width < 1 || main.height < 1) {
			return false;
		}
		GlSnapshot snapshot = GlSnapshot.takeForPasses(PackRuntime.MAX_UNITS);
		try {
			PackHost.run(minecraft, main);
		} finally {
			snapshot.restore();
		}
		// A pack that failed while drawing turns itself off (and one not read yet has no runtime): the built-in effects have the frame.
		return PackHost.running();
	}

	/** Marks where the GPU starts on one of the built-in passes, for the pack's timers; nothing without a pack or without timers. */
	private static void mark(String label) {
		if (PackHost.running()) {
			GpuTimers.mark(label);
		}
	}

	private static void run(Minecraft minecraft) {
		boolean packDrew = runPack(minecraft);
		boolean occlusion = ClientConfig.get(LegacyVisualOptions.SSAO) && SceneDepth.ready();
		boolean depthOfField = ClientConfig.get(LegacyVisualOptions.DOF) && SceneDepth.ready();
		boolean tone = ClientConfig.get(LegacyVisualOptions.GRADE) && !gradeChangesNothing();
		boolean motion = ClientConfig.get(LegacyVisualOptions.MOTION_BLUR);
		boolean antialias = ClientConfig.get(LegacyVisualOptions.FXAA);
		boolean sharp = ClientConfig.get(LegacyVisualOptions.SHARPEN);
		boolean glow = ClientConfig.get(LegacyVisualOptions.BLOOM);
		long now = System.nanoTime();
		long frameNanos = lastFrameNanos < 0 ? 0 : now - lastFrameNanos;
		lastFrameNanos = now;
		boolean packOnly = packDrew && !ClientConfig.get(LegacyVisualOptions.EFFECTS_WITH_PACK);
		if (!motion || packOnly) {
			historyValid = false;
		}
		if (packOnly) {
			// The pack decides how the picture looks (its own occlusion, antialiasing, bloom): these would be applied a second time,
			// at the price of several full-screen passes.
			return;
		}
		if (!(occlusion || depthOfField || tone || motion || antialias || sharp || glow) || unavailable
				|| !GLX.useFbo()) {
			return;
		}
		RenderTarget main = minecraft.getRenderTarget();
		if (main == null || main.frameBufferId < 0 || main.width < 1 || main.height < 1) {
			return;
		}
		if (grade == null && !initialise()) {
			return;
		}

		GlSnapshot snapshot = GlSnapshot.takeForPasses();
		try {
			ensureTargets(main.width, main.height);
			PostTarget current = first;
			mark("built-in: copy in");
			blit(main.frameBufferId, main.width, main.height, current);
			if (occlusion || depthOfField) {
				SceneDepth.captureHand(main);
			}
			if (occlusion) {
				mark("built-in: ssao");
				PostTarget out = other(current);
				ssaoPass.run(current, out);
				current = out;
			}
			if (depthOfField) {
				mark("built-in: depth of field");
				PostTarget out = other(current);
				dofPass.run(current, out, frameNanos);
				current = out;
			}
			if (tone) {
				mark("built-in: grade");
				current = runGrade(current);
			}
			if (antialias) {
				mark("built-in: fxaa");
				current = runFxaa(current);
			}
			if (sharp) {
				mark("built-in: sharpen");
				current = runSharpen(current);
			}
			if (glow) {
				mark("built-in: bloom");
				current = runBloom(current);
			}
			if (motion) {
				mark("built-in: motion blur");
				current = runMotionBlur(current, frameNanos);
			}
			mark("built-in: copy out");
			blit(current.framebuffer, current.width, current.height, main.frameBufferId);
			mark(PackHost.GUI_LABEL);
		} catch (RuntimeException e) {
			disable("a pass failed", e);
		} finally {
			snapshot.restore();
		}
	}

	/** The colour grade is on but every value is at its default, so its pass would only copy the picture. */
	private static boolean gradeChangesNothing() {
		return PostMath.isNeutralGrade(ClientConfig.get(LegacyVisualOptions.GRADE_BRIGHTNESS), ClientConfig.get(LegacyVisualOptions.GRADE_CONTRAST),
			ClientConfig.get(LegacyVisualOptions.GRADE_GAMMA), ClientConfig.get(LegacyVisualOptions.GRADE_SATURATION),
			ClientConfig.get(LegacyVisualOptions.GRADE_VIBRANCE), ClientConfig.get(LegacyVisualOptions.GRADE_TEMPERATURE),
			ClientConfig.get(LegacyVisualOptions.GRADE_TINT));
	}

	private static PostTarget other(PostTarget current) {
		return current == first ? second : first;
	}

	private static PostTarget runGrade(PostTarget source) {
		PostTarget out = other(source);
		grade.use();
		grade.sampler("source", 0);
		grade.uniform("brightness", PostMath.scaled(ClientConfig.get(LegacyVisualOptions.GRADE_BRIGHTNESS)));
		grade.uniform("contrast", PostMath.scaled(ClientConfig.get(LegacyVisualOptions.GRADE_CONTRAST)));
		grade.uniform("gamma", PostMath.scaled(ClientConfig.get(LegacyVisualOptions.GRADE_GAMMA)));
		grade.uniform("saturation", PostMath.scaled(ClientConfig.get(LegacyVisualOptions.GRADE_SATURATION)));
		grade.uniform("vibrance", PostMath.scaled(ClientConfig.get(LegacyVisualOptions.GRADE_VIBRANCE)));
		grade.uniform("temperature", PostMath.scaled(ClientConfig.get(LegacyVisualOptions.GRADE_TEMPERATURE)));
		grade.uniform("tint", PostMath.scaled(ClientConfig.get(LegacyVisualOptions.GRADE_TINT)));
		draw(source, null, out);
		return out;
	}

	private static PostTarget runFxaa(PostTarget source) {
		PostTarget out = other(source);
		fxaa.use();
		fxaa.sampler("source", 0);
		fxaa.uniform("texel", 1.0F / source.width, 1.0F / source.height);
		draw(source, null, out);
		return out;
	}

	private static PostTarget runSharpen(PostTarget source) {
		PostTarget out = other(source);
		sharpen.use();
		sharpen.sampler("source", 0);
		sharpen.uniform("texel", 1.0F / source.width, 1.0F / source.height);
		sharpen.uniform("sharpness", PostMath.fraction(ClientConfig.get(LegacyVisualOptions.SHARPEN_STRENGTH)));
		draw(source, null, out);
		return out;
	}

	private static PostTarget runBloom(PostTarget source) {
		bloomExtract.use();
		bloomExtract.sampler("source", 0);
		bloomExtract.uniform("texel", 1.0F / source.width, 1.0F / source.height);
		bloomExtract.uniform("threshold", PostMath.fraction(ClientConfig.get(LegacyVisualOptions.BLOOM_THRESHOLD)));
		draw(source, null, glowA);

		blur.use();
		blur.sampler("source", 0);
		blur.uniform("direction", 1.0F / glowA.width, 0.0F);
		draw(glowA, null, glowB);
		blur.uniform("direction", 0.0F, 1.0F / glowB.height);
		draw(glowB, null, glowA);

		PostTarget out = other(source);
		bloomCombine.use();
		bloomCombine.sampler("source", 0);
		bloomCombine.sampler("glow", 1);
		bloomCombine.uniform("intensity", 2.0F * PostMath.fraction(ClientConfig.get(LegacyVisualOptions.BLOOM_INTENSITY)));
		draw(source, glowA, out);
		return out;
	}

	private static PostTarget runMotionBlur(PostTarget source, long frameNanos) {
		PostTarget previous = historyA;
		PostTarget out = historyB;
		float retention = historyValid
			? PostMath.retention(ClientConfig.get(LegacyVisualOptions.MOTION_BLUR_STRENGTH), frameNanos)
			: 0.0F;
		motionBlur.use();
		motionBlur.sampler("source", 0);
		motionBlur.sampler("history", 1);
		motionBlur.uniform("retention", retention);
		draw(source, previous, out);
		historyA = out;
		historyB = previous;
		historyValid = true;
		return out;
	}

	/** One full-screen pass with the program already in use: {@code source} on unit 0, {@code extra} on 1. */
	private static void draw(PostTarget source, PostTarget extra, PostTarget out) {
		Quad.draw(out, source.texture, extra == null ? 0 : extra.texture);
	}

	private static void blit(int framebuffer, int width, int height, PostTarget out) {
		blit(framebuffer, width, height, out.framebuffer);
	}

	private static void blit(int from, int width, int height, int to) {
		GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from);
		GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, to);
		GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
	}

	private static void ensureTargets(int width, int height) {
		if (first != null && first.hasSize(width, height)) {
			return;
		}
		deleteTargets();
		first = PostTarget.create(width, height);
		second = PostTarget.create(width, height);
		historyA = PostTarget.create(width, height);
		historyB = PostTarget.create(width, height);
		glowA = PostTarget.create(PostMath.half(width), PostMath.half(height));
		glowB = PostTarget.create(PostMath.half(width), PostMath.half(height));
		historyValid = false;
	}

	private static void deleteTargets() {
		for (PostTarget target : new PostTarget[] {first, second, historyA, historyB, glowA, glowB}) {
			if (target != null) {
				target.delete();
			}
		}
		first = second = historyA = historyB = glowA = glowB = null;
	}

	private static boolean initialise() {
		GLCapabilities caps = GL.getCapabilities();
		if (!caps.OpenGL30) {
			disable("OpenGL 3.0 is required", null);
			return false;
		}
		GlSnapshot snapshot = GlSnapshot.takeForPasses();
		try {
			ShaderProgram loadedGrade = ShaderProgram.load(VERTEX, "grade.fsh");
			fxaa = ShaderProgram.load(VERTEX, "fxaa.fsh");
			sharpen = ShaderProgram.load(VERTEX, "sharpen.fsh");
			bloomExtract = ShaderProgram.load(VERTEX, "bloom_extract.fsh");
			blur = ShaderProgram.load(VERTEX, "blur.fsh");
			bloomCombine = ShaderProgram.load(VERTEX, "bloom_combine.fsh");
			motionBlur = ShaderProgram.load(VERTEX, "motion_blur.fsh");
			ssaoPass.load(VERTEX);
			dofPass.load(VERTEX);
			// Set last: its being non-null is what tells apply() that everything above built.
			grade = loadedGrade;
			LOGGER.info("Post-processing shaders ready");
			return true;
		} catch (IllegalStateException e) {
			grade = null;
			disable("a shader did not build", e);
			return false;
		} finally {
			snapshot.restore();
		}
	}

	private static void disable(String reason, Exception cause) {
		unavailable = true;
		deleteTargets();
		ssaoPass.release();
		dofPass.release();
		SceneDepth.release();
		LOGGER.error("Screen effects turned off: {}", reason, cause);
	}
}
