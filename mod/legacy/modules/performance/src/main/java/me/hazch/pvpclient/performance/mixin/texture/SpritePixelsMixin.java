package me.hazch.pvpclient.performance.mixin.texture;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.awt.image.BufferedImage;
import me.hazch.pvpclient.performance.texture.ImagePixels;
import net.minecraft.client.render.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * An atlas sprite's image (every block and item texture) is read through {@link ImagePixels}: same pixels, without the JDK's per-pixel
 * colour model calls.
 */
@Mixin(TextureAtlasSprite.class)
abstract class SpritePixelsMixin {

	@WrapOperation(
		method = "load([Ljava/awt/image/BufferedImage;Lnet/minecraft/client/resource/metadata/AnimationMetadata;)V",
		at = @At(value = "INVOKE", target = "Ljava/awt/image/BufferedImage;getRGB(IIII[III)[I", remap = false)
	)
	private int[] pvpclient$fastPixels(BufferedImage image, int x, int y, int width, int height, int[] out, int offset, int scan,
		Operation<int[]> original) {
		return ImagePixels.getRGB(image, x, y, width, height, out, offset, scan);
	}
}
