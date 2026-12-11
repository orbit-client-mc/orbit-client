package me.hazch.pvpclient.font.mixin;

import java.awt.image.BufferedImage;
import java.io.InputStream;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.font.CustomFont;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.resource.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** The glyph widths are measured on the custom font's page when there is one (see {@link CustomFont}). */
@Mixin(TextRenderer.class)
abstract class TextRendererMixin {

	@Shadow
	@Final
	private Identifier fontLocation;

	@WrapOperation(method = "init()V", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/render/texture/TextureUtil;readImage(Ljava/io/InputStream;)Ljava/awt/image/BufferedImage;"))
	private BufferedImage pvpclient$measureCustomFont(InputStream stream, Operation<BufferedImage> original) {
		return CustomFont.page(fontLocation, original.call(stream));
	}
}
