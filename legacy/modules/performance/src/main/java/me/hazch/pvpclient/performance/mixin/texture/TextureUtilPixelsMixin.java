package me.hazch.pvpclient.performance.mixin.texture;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.awt.image.BufferedImage;
import me.hazch.pvpclient.performance.texture.ImagePixels;
import net.minecraft.client.render.texture.TextureUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Plain textures (GUI, entities, armour, skies) are read through {@link ImagePixels}: same pixels, without the JDK's per-pixel
 * colour model calls.
 */
@Mixin(TextureUtil.class)
abstract class TextureUtilPixelsMixin {

	@WrapOperation(
		method = {
			"upload(Ljava/awt/image/BufferedImage;IIZZ)V",
			"getPixels(Lnet/minecraft/client/resource/manager/ResourceManager;Lnet/minecraft/resource/Identifier;)[I"
		},
		at = @At(value = "INVOKE", target = "Ljava/awt/image/BufferedImage;getRGB(IIII[III)[I", remap = false)
	)
	private static int[] pvpclient$fastPixels(BufferedImage image, int x, int y, int width, int height, int[] out, int offset, int scan,
		Operation<int[]> original) {
		return ImagePixels.getRGB(image, x, y, width, height, out, offset, scan);
	}
}
