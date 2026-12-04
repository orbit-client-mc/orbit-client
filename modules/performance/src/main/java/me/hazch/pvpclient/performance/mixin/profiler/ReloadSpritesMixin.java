package me.hazch.pvpclient.performance.mixin.profiler;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import me.hazch.pvpclient.performance.profiler.ReloadTimes;
import java.awt.image.BufferedImage;
import net.minecraft.client.render.texture.TextureAtlasSprite;
import net.minecraft.client.resource.metadata.AnimationMetadata;
import org.spongepowered.asm.mixin.Mixin;

/** Times {@code TextureAtlasSprite} for the reload log, see {@link ReloadTimes}. */
@Mixin(TextureAtlasSprite.class)
abstract class ReloadSpritesMixin {

	@WrapMethod(method = "load([Ljava/awt/image/BufferedImage;Lnet/minecraft/client/resource/metadata/AnimationMetadata;)V")
	private void pvpclient$timePixels(BufferedImage[] images, AnimationMetadata animation, Operation<Void> original) {
		long started = System.nanoTime();
		try {
			original.call(images, animation);
		} finally {
			ReloadTimes.add(ReloadTimes.Stage.SPRITE_PIXELS, System.nanoTime() - started);
		}
	}

	@WrapMethod(method = "applyMipmaps(I)V")
	private void pvpclient$timeMipmaps(int levels, Operation<Void> original) {
		long started = System.nanoTime();
		try {
			original.call(levels);
		} finally {
			ReloadTimes.add(ReloadTimes.Stage.MIPMAPS, System.nanoTime() - started);
		}
	}
}
