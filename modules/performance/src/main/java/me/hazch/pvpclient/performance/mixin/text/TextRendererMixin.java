package me.hazch.pvpclient.performance.mixin.text;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.performance.PerformanceOptions;
import me.hazch.pvpclient.performance.text.GlyphBatch;
import me.hazch.pvpclient.performance.text.GlyphQuads;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.resource.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Batched text (see {@link GlyphBatch}) and no string copy per colour code. The batch is drawn before every
 * colour change and before the underline/strikethrough lines, so the draw order and colours stay vanilla.
 */
@Mixin(TextRenderer.class)
abstract class TextRendererMixin {

	private static final String DRAW_LAYER = "drawLayer(Ljava/lang/String;Z)V";

	@Shadow
	private int[] characterWidths;

	@Shadow
	private byte[] glyphSizes;

	/** Refilled for every character (no per-glyph allocation); render thread only. */
	@Unique
	private final GlyphQuads.Glyph pvpclient$glyph = new GlyphQuads.Glyph();

	@Shadow
	@Final
	private Identifier fontLocation;

	@Shadow
	@Final
	private TextureManager textureManager;

	@Shadow
	private float x;

	@Shadow
	private float y;

	@Unique
	private boolean pvpclient$batching;

	/** Colour of the glyphs being drawn, as last set through {@code GlStateManager.color4f} by this renderer. */
	@Unique
	private float pvpclient$red = 1.0F;
	@Unique
	private float pvpclient$green = 1.0F;
	@Unique
	private float pvpclient$blue = 1.0F;

	@Shadow
	private Identifier getFontPage(int page) {
		throw new AssertionError();
	}

	@Inject(method = DRAW_LAYER, at = @At("HEAD"))
	private void pvpclient$beginBatch(String text, boolean shadow, CallbackInfo ci) {
		pvpclient$batching = ClientConfig.get(PerformanceOptions.BATCHED_TEXT);
		if (pvpclient$batching) {
			GlyphBatch.INSTANCE.begin();
		}
	}

	@Inject(method = DRAW_LAYER, at = {
		@At(value = "INVOKE", target = "Lnet/minecraft/client/render/platform/GlStateManager;color4f(FFFF)V"),
		@At(value = "INVOKE", target = "Lnet/minecraft/client/render/vertex/Tesselator;getInstance()Lnet/minecraft/client/render/vertex/Tesselator;"),
		@At("RETURN")
	})
	private void pvpclient$flushBatch(String text, boolean shadow, CallbackInfo ci) {
		if (pvpclient$batching) {
			GlyphBatch.INSTANCE.flush();
		}
	}

	@Inject(method = "drawBasicGlyph", at = @At("HEAD"), cancellable = true)
	private void pvpclient$batchBasicGlyph(int index, boolean italic, CallbackInfoReturnable<Float> cir) {
		if (pvpclient$batching) {
			GlyphQuads.Glyph glyph = GlyphQuads.basic(pvpclient$glyph, index, characterWidths[index], italic, x, y);
			GlyphBatch.INSTANCE.add(fontLocation, textureManager, glyph, pvpclient$red, pvpclient$green, pvpclient$blue);
			cir.setReturnValue(glyph.advance());
		}
	}

	@Inject(method = "drawUnicodeGlyph", at = @At("HEAD"), cancellable = true)
	private void pvpclient$batchUnicodeGlyph(char chr, boolean italic, CallbackInfoReturnable<Float> cir) {
		if (pvpclient$batching) {
			GlyphQuads.Glyph glyph = GlyphQuads.unicode(pvpclient$glyph, chr, glyphSizes[chr], italic, x, y);
			if (!glyph.isEmpty()) {
				GlyphBatch.INSTANCE.add(getFontPage(GlyphQuads.unicodePage(chr)), textureManager, glyph,
					pvpclient$red, pvpclient$green, pvpclient$blue);
			}
			cir.setReturnValue(glyph.advance());
		}
	}

	/** Remembers the text colour (initial colour, colour codes, reset) for captured glyphs. */
	@WrapOperation(
		method = {DRAW_LAYER, "drawLayer(Ljava/lang/String;FFIZ)I"},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/platform/GlStateManager;color4f(FFFF)V")
	)
	private void pvpclient$trackColor(float red, float green, float blue, float alpha, Operation<Void> original) {
		pvpclient$red = red;
		pvpclient$green = green;
		pvpclient$blue = blue;
		original.call(red, green, blue, alpha);
	}

	/** Vanilla lower-cases the whole string for every colour code just to read one character. */
	@WrapOperation(
		method = DRAW_LAYER,
		at = @At(value = "INVOKE", target = "Ljava/lang/String;toLowerCase(Ljava/util/Locale;)Ljava/lang/String;", remap = false)
	)
	private String pvpclient$skipLowerCaseCopy(String text, java.util.Locale locale, Operation<String> original) {
		return text;
	}

	/** ...and lower-cases only the code character instead (ordinal 1: the {@code charAt(i + 1)} after it). */
	@ModifyExpressionValue(
		method = DRAW_LAYER,
		at = @At(value = "INVOKE", target = "Ljava/lang/String;charAt(I)C", ordinal = 1, remap = false)
	)
	private char pvpclient$lowerCaseCode(char code) {
		return Character.toLowerCase(code);
	}
}
