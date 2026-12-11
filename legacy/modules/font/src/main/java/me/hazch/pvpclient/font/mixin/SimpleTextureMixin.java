package me.hazch.pvpclient.font.mixin;

import java.awt.image.BufferedImage;
import java.io.InputStream;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.font.CustomFont;
import net.minecraft.client.render.texture.SimpleTexture;
import net.minecraft.resource.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** The font page's texture is made from the custom font's page when there is one (see {@link CustomFont}). */
@Mixin(SimpleTexture.class)
abstract class SimpleTextureMixin {

	@Shadow
	@Final
	protected Identifier location;

	@WrapOperation(method = "load", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/render/texture/TextureUtil;readImage(Ljava/io/InputStream;)Ljava/awt/image/BufferedImage;"))
	private BufferedImage pvpclient$drawCustomFont(InputStream stream, Operation<BufferedImage> original) {
		return CustomFont.page(location, original.call(stream));
	}
}
