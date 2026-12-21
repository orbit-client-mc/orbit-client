package me.hazch.pvpclient.brand;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LogoRenderer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.util.ARGB;
import org.joml.Matrix3x2fStack;

/**
 * "◯rbit client", small and centred in the gap under the game's logo: on the title screen between the logo and the
 * buttons, and on the loading screen between Mojang's logo and the progress bar. Left out when the gap is too short.
 * The light badge on both: the loading screen is red or black here, not white as in 1.8.9.
 */
public final class BrandBadge {

	/** Texture pixels per GUI pixel. */
	private static final float SCALE = 4.0F;
	private static final int MIN_MARGIN = 2;
	/** The "Java Edition" strip overlaps the logo by 7 GUI pixels and is 14 tall (see {@link LogoRenderer}). */
	private static final int EDITION_OVERLAP = 7;
	private static final int EDITION_HEIGHT = 14;
	static final int TITLE_LOGO_BOTTOM = LogoRenderer.DEFAULT_HEIGHT_OFFSET + LogoRenderer.LOGO_HEIGHT
		- EDITION_OVERLAP + EDITION_HEIGHT;
	/** The title screen lays out its first row of buttons this far below a quarter of its height. */
	private static final int BUTTONS_BELOW_QUARTER = 48;
	private static final int QUARTERS = 4;

	private BrandBadge() {
	}

	/** Before the first loading screen, with the game's own textures for it. */
	public static void registerTexture(TextureManager textures) {
		textures.registerAndLoad(BadgeTexture.ID, new BadgeTexture());
	}

	/** On the title screen; {@code color} is the one its version line is drawn with, so the badge fades in with it. */
	public static void drawOnTitleScreen(GuiGraphicsExtractor graphics, int color) {
		int buttonsTop = graphics.guiHeight() / QUARTERS + BUTTONS_BELOW_QUARTER;
		draw(graphics, TITLE_LOGO_BOTTOM, buttonsTop, ARGB.alpha(color));
	}

	/**
	 * On the loading screen, under Mojang's logo and with its opacity.
	 *
	 * @param logoBottom the GUI y where the logo ends
	 * @param barTop     the GUI y where the progress bar starts
	 */
	public static void drawOnLoadingScreen(GuiGraphicsExtractor graphics, int logoBottom, int barTop, int logoColor) {
		draw(graphics, logoBottom, barTop, ARGB.alpha(logoColor));
	}

	private static void draw(GuiGraphicsExtractor graphics, int gapTop, int gapBottom, int alpha) {
		int textureWidth = BadgeTexture.width();
		int textureHeight = BadgeTexture.height();
		if (textureWidth == 0 || alpha == 0) {
			return;
		}
		float width = textureWidth / SCALE;
		float height = textureHeight / SCALE;
		float top = centredTop(gapTop, gapBottom, height);
		if (Float.isNaN(top)) {
			return;
		}
		Matrix3x2fStack pose = graphics.pose();
		pose.pushMatrix();
		pose.translate((graphics.guiWidth() - width) / 2, top);
		pose.scale(1 / SCALE);
		graphics.blit(RenderPipelines.GUI_TEXTURED, BadgeTexture.ID, 0, 0, 0.0F, 0.0F, textureWidth, textureHeight,
			textureWidth, textureHeight, ARGB.white(alpha));
		pose.popMatrix();
	}

	/** Where something {@code height} tall goes to sit centred in the gap; NaN when it does not fit with a margin. */
	static float centredTop(int gapTop, int gapBottom, float height) {
		float room = gapBottom - gapTop;
		if (room < height + MIN_MARGIN * 2) {
			return Float.NaN;
		}
		return gapTop + (room - height) / 2;
	}
}
