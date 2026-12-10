package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import me.hazch.pvpclient.nametags.NameTagRendering;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.TextFeatureRenderer;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TextFeatureRenderer.class)
abstract class TextFeatureRendererMixin {
	@Inject(method = "buildGroup", at = @At("HEAD"))
	private void pvpclient$beginPass(FeatureFrameContext context, List<TextFeatureRenderer.Submit> submits,
			CallbackInfo info) {
		NameTagRendering.beginPass();
	}

	@Inject(method = "buildGroup", at = @At("RETURN"))
	private void pvpclient$endPass(FeatureFrameContext context, List<TextFeatureRenderer.Submit> submits,
			CallbackInfo info) {
		NameTagRendering.endPass();
	}

	// The plain text of every submit; the one with an outline is not a name tag.
	@WrapOperation(method = "renderText", require = 1, at = @At(value = "INVOKE", ordinal = 0,
			target = "Lnet/minecraft/client/gui/Font;prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;"))
	private static Font.PreparedText pvpclient$prepareName(Font font, FormattedCharSequence text, float x, float y,
			int color, boolean shadow, boolean inverseDepth, int backgroundColor,
			Operation<Font.PreparedText> original) {
		return NameTagRendering.prepare(font, text, x, y, color, shadow, backgroundColor,
				() -> original.call(font, text, x, y, color, shadow, inverseDepth, backgroundColor));
	}
}
