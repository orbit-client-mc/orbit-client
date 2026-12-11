package me.hazch.pvpclient.performance.mixin.profiler;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import me.hazch.pvpclient.performance.profiler.ReloadTimes;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import net.minecraft.client.render.texture.TextureUtil;
import org.spongepowered.asm.mixin.Mixin;

/** Times {@code TextureUtil} for the reload log, see {@link ReloadTimes}. */
@Mixin(TextureUtil.class)
abstract class ReloadDecodeMixin {

	@WrapMethod(method = "readImage(Ljava/io/InputStream;)Ljava/awt/image/BufferedImage;")
	private static BufferedImage pvpclient$timeDecode(InputStream stream, Operation<BufferedImage> original) {
		long started = System.nanoTime();
		try {
			return original.call(stream);
		} finally {
			ReloadTimes.add(ReloadTimes.Stage.PNG_DECODE, System.nanoTime() - started);
		}
	}
}
