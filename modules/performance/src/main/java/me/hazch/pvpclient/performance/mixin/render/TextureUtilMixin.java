package me.hazch.pvpclient.performance.mixin.render;

import java.awt.image.BufferedImage;

import me.hazch.pvpclient.performance.texture.UploadRows;
import net.minecraft.client.render.texture.TextureUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Image uploads allocate a pixel array the size of the image, not 16 MiB (see {@link UploadRows}). */
@Mixin(TextureUtil.class)
abstract class TextureUtilMixin {

	/** Local 7 is vanilla's rows-per-slice {@code k = 4194304 / width} (after the image, 4 args, width, height). */
	@ModifyVariable(method = "upload(Ljava/awt/image/BufferedImage;IIZZ)V", at = @At("STORE"), index = 7)
	private static int pvpclient$sliceToImageHeight(int vanillaRows, BufferedImage texture) {
		return UploadRows.perSlice(vanillaRows, texture.getHeight());
	}
}
