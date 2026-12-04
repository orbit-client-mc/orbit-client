package me.hazch.pvpclient.visual.post;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.render.platform.GlStateManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;

/**
 * A stretch in which the game's own drawing code may run in the middle of a pass made of raw GL calls (the shadow map is: its
 * terrain is drawn with raw state, and the entities after it are drawn by the game, through {@code GlStateManager}).
 *
 * <p>{@code GlStateManager} keeps a copy of the state and skips a call that would not change the copy. Raw calls change GL and not
 * the copy, so the two have to be made to agree on the way in, or the game's first call to disable what the pass left enabled does
 * nothing; and again on the way out, or the game goes on believing in what its own drawing left behind. On the way out GL is put
 * back to what it was on the way in, through the game's own setters (so that GL and the copy move together) and then raw.
 *
 * <p>The state covered is what entities, block entities and the lightmap change; the rest of the game's cache (fog settings, texture
 * generation, stencil, the clear values) is not touched by them. Render thread only.
 */
final class GameGlScope implements AutoCloseable {

	/** The texture units the game's drawing of entities uses: the model's, the lightmap and the overlay of a hurt mob. */
	private static final int UNITS = 3;
	private static final int COLOR_PARTS = 4;

	/** Deepest a matrix stack of the fixed pipeline is guaranteed to go: a pop that runs past it would have nothing left to pop. */
	private static final int MAX_STACK_DEPTH = 32;

	private final GlSnapshot raw;
	private final List<Runnable> before;
	private final int modelViewDepth;
	private final int projectionDepth;
	private final int matrixMode;

	private GameGlScope(GlSnapshot raw, List<Runnable> before, int modelViewDepth, int projectionDepth, int matrixMode) {
		this.raw = raw;
		this.before = before;
		this.modelViewDepth = modelViewDepth;
		this.projectionDepth = projectionDepth;
		this.matrixMode = matrixMode;
	}

	/** Reads GL as it is, makes the game's copy say the same, and remembers it. {@code units} is how many texture units are saved. */
	static GameGlScope open(int units) {
		GlSnapshot raw = GlSnapshot.capture(units);
		List<Runnable> before = capture();
		before.forEach(Runnable::run);
		return new GameGlScope(raw, before, GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH),
			GL11.glGetInteger(GL11.GL_PROJECTION_STACK_DEPTH), GL11.glGetInteger(GL11.GL_MATRIX_MODE));
	}

	/** GL and the game's copy are back to what they were when the scope was opened. */
	@Override
	public void close() {
		popBackTo(GL11.GL_MODELVIEW, modelViewDepth);
		popBackTo(GL11.GL_PROJECTION, projectionDepth);
		GL11.glMatrixMode(matrixMode);
		before.forEach(Runnable::run);
		raw.restore();
		syncCache();
	}

	/**
	 * A renderer that failed between a push and its pop leaves the stack deeper than it found it, and everything drawn afterwards
	 * (the rest of the map, then the world) would pop one level short. Pops what was added; a stack that is already shallower cannot be
	 * mended.
	 */
	private static void popBackTo(int mode, int depth) {
		GL11.glMatrixMode(mode);
		int stack = mode == GL11.GL_MODELVIEW ? GL11.GL_MODELVIEW_STACK_DEPTH : GL11.GL_PROJECTION_STACK_DEPTH;
		for (int i = 0; i < MAX_STACK_DEPTH && GL11.glGetInteger(stack) > depth; i++) {
			GL11.glPopMatrix();
		}
	}

	/**
	 * Makes the game's copy say what GL says. For the end of a pass whose raw state is put back after the scope: whatever the
	 * scope left the copy at is then wrong for it.
	 */
	static void syncCache() {
		capture().forEach(Runnable::run);
	}

	/** Reads the state now; each entry puts back what it read, through the game's own setters. */
	private static List<Runnable> capture() {
		List<Runnable> state = new ArrayList<>();
		state.add(alphaTest());
		state.add(lighting());
		state.add(colorMaterial());
		state.add(blend());
		state.add(depth());
		state.add(cull());
		state.add(polygonOffset());
		state.add(normals());
		state.add(shadeModelAndMask());
		state.add(fog());
		state.add(color());
		state.add(textures());
		return state;
	}

	private static Runnable alphaTest() {
		boolean enabled = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
		int func = GL11.glGetInteger(GL11.GL_ALPHA_TEST_FUNC);
		float reference = GL11.glGetFloat(GL11.GL_ALPHA_TEST_REF);
		return () -> {
			toggle(enabled, GlStateManager::enableAlphaTest, GlStateManager::disableAlphaTest);
			GlStateManager.alphaFunc(func, reference);
		};
	}

	private static Runnable lighting() {
		boolean enabled = GL11.glIsEnabled(GL11.GL_LIGHTING);
		boolean first = GL11.glIsEnabled(GL11.GL_LIGHT0);
		boolean second = GL11.glIsEnabled(GL11.GL_LIGHT1);
		return () -> {
			toggle(enabled, GlStateManager::enableLighting, GlStateManager::disableLighting);
			toggle(first, () -> GlStateManager.enableLight(0), () -> GlStateManager.disableLight(0));
			toggle(second, () -> GlStateManager.enableLight(1), () -> GlStateManager.disableLight(1));
		};
	}

	private static Runnable colorMaterial() {
		boolean enabled = GL11.glIsEnabled(GL11.GL_COLOR_MATERIAL);
		int face = GL11.glGetInteger(GL11.GL_COLOR_MATERIAL_FACE);
		int mode = GL11.glGetInteger(GL11.GL_COLOR_MATERIAL_PARAMETER);
		return () -> {
			toggle(enabled, GlStateManager::enableColorMaterial, GlStateManager::disableColorMaterial);
			GlStateManager.colorMaterial(face, mode);
		};
	}

	private static Runnable blend() {
		boolean enabled = GL11.glIsEnabled(GL11.GL_BLEND);
		int sourceColor = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
		int destinationColor = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
		int sourceAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
		int destinationAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
		return () -> {
			toggle(enabled, GlStateManager::enableBlend, GlStateManager::disableBlend);
			GlStateManager.blendFuncSeparate(sourceColor, destinationColor, sourceAlpha, destinationAlpha);
		};
	}

	private static Runnable depth() {
		boolean enabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
		int func = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
		boolean mask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
		return () -> {
			toggle(enabled, GlStateManager::enableDepthTest, GlStateManager::disableDepthTest);
			GlStateManager.depthFunc(func);
			GlStateManager.depthMask(mask);
		};
	}

	private static Runnable cull() {
		boolean enabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
		int mode = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);
		return () -> {
			toggle(enabled, GlStateManager::enableCull, GlStateManager::disableCull);
			GlStateManager.cullFace(mode);
		};
	}

	private static Runnable polygonOffset() {
		boolean enabled = GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL);
		float factor = GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_FACTOR);
		float units = GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_UNITS);
		return () -> {
			toggle(enabled, GlStateManager::enablePolygonOffset, GlStateManager::disablePolygonOffset);
			GlStateManager.polygonOffset(factor, units);
		};
	}

	private static Runnable normals() {
		boolean normalize = GL11.glIsEnabled(GL11.GL_NORMALIZE);
		boolean rescale = GL11.glIsEnabled(GL12.GL_RESCALE_NORMAL);
		return () -> {
			toggle(normalize, GlStateManager::enableNormalize, GlStateManager::disableNormalize);
			toggle(rescale, GlStateManager::enableRescaleNormal, GlStateManager::disableRescaleNormal);
		};
	}

	private static Runnable shadeModelAndMask() {
		int shadeModel = GL11.glGetInteger(GL11.GL_SHADE_MODEL);
		ByteBuffer mask = ByteBuffer.allocateDirect(COLOR_PARTS);
		GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, mask);
		boolean red = mask.get(0) != 0;
		boolean green = mask.get(1) != 0;
		boolean blue = mask.get(2) != 0;
		boolean alpha = mask.get(3) != 0;
		return () -> {
			GlStateManager.shadeModel(shadeModel);
			GlStateManager.colorMask(red, green, blue, alpha);
		};
	}

	private static Runnable fog() {
		boolean enabled = GL11.glIsEnabled(GL11.GL_FOG);
		return () -> toggle(enabled, GlStateManager::enableFog, GlStateManager::disableFog);
	}

	private static Runnable color() {
		float[] color = new float[COLOR_PARTS];
		GL11.glGetFloatv(GL11.GL_CURRENT_COLOR, color);
		return () -> GlStateManager.color4f(color[0], color[1], color[2], color[3]);
	}

	/** The 2D texture of each unit and whether it is on, and which unit is the active one. */
	private static Runnable textures() {
		int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE) - GL13.GL_TEXTURE0;
		int[] bound = new int[UNITS];
		boolean[] enabled = new boolean[UNITS];
		for (int unit = 0; unit < UNITS; unit++) {
			GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
			bound[unit] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
			enabled[unit] = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
		}
		GL13.glActiveTexture(GL13.GL_TEXTURE0 + active);
		return () -> {
			for (int unit = 0; unit < UNITS; unit++) {
				selectUnit(unit);
				GlStateManager.bindTexture(bound[unit]);
				toggle(enabled[unit], GlStateManager::enableTexture, GlStateManager::disableTexture);
			}
			selectUnit(active);
		};
	}

	/**
	 * Makes {@code unit} the active one for GL and for the game's copy, whatever either believed. The game skips a call that asks
	 * for the unit it believes is active, so another is asked for first: the second call is then always a real change.
	 */
	private static void selectUnit(int unit) {
		GlStateManager.activeTexture(GL13.GL_TEXTURE0 + (unit == 0 ? 1 : 0));
		GlStateManager.activeTexture(GL13.GL_TEXTURE0 + unit);
	}

	private static void toggle(boolean enabled, Runnable enable, Runnable disable) {
		if (enabled) {
			enable.run();
		} else {
			disable.run();
		}
	}
}
