package me.hazch.pvpclient.visual.post;

import me.hazch.pvpclient.visual.shaderpack.gbuffers.ProgramState;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

/**
 * The blending and alpha test a pack asks of one of its programs ({@code blend.*} and {@code alphaTest.*}), put on while that
 * program draws and taken off when it is done.
 *
 * The game sets its own blending and alpha test inside the very calls a stage wraps (the outline of a block, the cracks of a mined
 * block), after the stage began, so what the pack asks for is only kept if the game's own changes are ignored meanwhile:
 * {@link #isBlendLocked} and {@link #isAlphaTestLocked} tell {@code GlStateManager} (see {@code GlStateManagerLockMixin}) to do
 * so. The game's cache of that state is then never touched, so it is true again as soon as the raw state is put back, which
 * is why the changes here are raw GL calls.
 */
final class StageStateOverride {

	private boolean blendLocked;
	private boolean blendWasOn;
	private int sourceRgb;
	private int destinationRgb;
	private int sourceAlpha;
	private int destinationAlpha;

	private boolean alphaLocked;
	private boolean alphaWasOn;
	private int alphaFunction;
	private float alphaReference;

	/** Whether the game's changes to the blending are being ignored. */
	boolean isBlendLocked() {
		return blendLocked;
	}

	/** Whether the game's changes to the alpha test are being ignored. */
	boolean isAlphaTestLocked() {
		return alphaLocked;
	}

	/** Puts {@code state} on over what is set now; whatever an earlier call changed is put back first. */
	void apply(ProgramState state) {
		restore();
		state.blend().ifPresent(this::applyBlend);
		state.alphaTest().ifPresent(this::applyAlphaTest);
	}

	/** Puts back what {@link #apply} replaced and listens to the game again; does nothing when nothing is replaced. */
	void restore() {
		if (blendLocked) {
			blendLocked = false;
			GL14.glBlendFuncSeparate(sourceRgb, destinationRgb, sourceAlpha, destinationAlpha);
			setCapability(GL11.GL_BLEND, blendWasOn);
		}
		if (alphaLocked) {
			alphaLocked = false;
			GL11.glAlphaFunc(alphaFunction, alphaReference);
			setCapability(GL11.GL_ALPHA_TEST, alphaWasOn);
		}
	}

	private void applyBlend(ProgramState.Blend blend) {
		blendWasOn = GL11.glIsEnabled(GL11.GL_BLEND);
		sourceRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
		destinationRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
		sourceAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
		destinationAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
		blendLocked = true;
		if (blend.enabled()) {
			GL14.glBlendFuncSeparate(blend.sourceRgb(), blend.destinationRgb(), blend.sourceAlpha(), blend.destinationAlpha());
		}
		setCapability(GL11.GL_BLEND, blend.enabled());
	}

	private void applyAlphaTest(ProgramState.AlphaTest test) {
		alphaWasOn = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
		alphaFunction = GL11.glGetInteger(GL11.GL_ALPHA_TEST_FUNC);
		alphaReference = GL11.glGetFloat(GL11.GL_ALPHA_TEST_REF);
		alphaLocked = true;
		if (test.enabled()) {
			GL11.glAlphaFunc(test.function(), test.reference());
		}
		setCapability(GL11.GL_ALPHA_TEST, test.enabled());
	}

	private static void setCapability(int capability, boolean on) {
		if (on) {
			GL11.glEnable(capability);
		} else {
			GL11.glDisable(capability);
		}
	}
}
