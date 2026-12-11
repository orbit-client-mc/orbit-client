package me.hazch.pvpclient.font.mixin;

import java.awt.image.BufferedImage;
import java.io.InputStream;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.font.CustomFont;
import me.hazch.pvpclient.font.TextBlend;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.resource.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * With a custom font (see {@link CustomFont}): the glyph widths are measured on its page, smooth text is drawn with
 * blending, and the two strikes of bold text are closer.
 */
@Mixin(TextRenderer.class)
abstract class TextRendererMixin {

	@Shadow
	@Final
	private Identifier fontLocation;

	@Shadow
	private float x;

	@Shadow
	private boolean unicode;

	@Shadow
	private float r;

	@Shadow
	private float g;

	@Shadow
	private float b;

	@Shadow
	private float a;

	@WrapOperation(method = "init()V", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/render/texture/TextureUtil;readImage(Ljava/io/InputStream;)Ljava/awt/image/BufferedImage;"))
	private BufferedImage pvpclient$measureCustomFont(InputStream stream, Operation<BufferedImage> original) {
		return CustomFont.page(fontLocation, original.call(stream));
	}

	/**
	 * Around the whole layer, so that glyphs a batch holds until its end are blended too. The alpha field changes as
	 * well as the colour, as colour codes in the text set the colour again from it.
	 */
	@WrapOperation(method = "drawLayer(Ljava/lang/String;FFIZ)I", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/render/TextRenderer;drawLayer(Ljava/lang/String;Z)V"))
	private void pvpclient$blendSmoothText(TextRenderer renderer, String text, boolean shadow, Operation<Void> original) {
		if (unicode || !CustomFont.isSmoothed(fontLocation) || !TextBlend.turnOn()) {
			original.call(renderer, text, shadow);
			return;
		}
		float alpha = a;
		a = TextBlend.opaque(alpha);
		GlStateManager.color4f(r, g, b, a);
		original.call(renderer, text, shadow);
		a = alpha;
		GlStateManager.color4f(r, g, b, a);
		TextBlend.turnOff();
	}

	/** Ordinal 1: the second strike of bold text. */
	@WrapOperation(method = "drawLayer(Ljava/lang/String;Z)V", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/render/TextRenderer;drawGlyph(CZ)F", ordinal = 1))
	private float pvpclient$tightenBold(TextRenderer renderer, char c, boolean italic, Operation<Float> original) {
		float pullBack = unicode ? 0.0F : CustomFont.boldPullBack(fontLocation, c);
		float start = x;
		x = start - pullBack;
		float advance = original.call(renderer, c, italic);
		x = start;
		return advance;
	}
}
