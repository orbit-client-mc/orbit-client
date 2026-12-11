package me.hazch.pvpclient.performance.mixin.texture;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.awt.image.BufferedImage;
import me.hazch.pvpclient.performance.texture.ImagePixels;
import net.minecraft.client.render.TextRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The font page's glyph widths are read through {@link ImagePixels}: same pixels, without the JDK's per-pixel
 * colour model calls.
 */
@Mixin(TextRenderer.class)
abstract class FontPixelsMixin {

	@WrapOperation(
		method = "init()V",
		at = @At(value = "INVOKE", target = "Ljava/awt/image/BufferedImage;getRGB(IIII[III)[I", remap = false)
	)
	private int[] pvpclient$fastPixels(BufferedImage image, int x, int y, int width, int height, int[] out, int offset, int scan,
		Operation<int[]> original) {
		return ImagePixels.getRGB(image, x, y, width, height, out, offset, scan);
	}
}
