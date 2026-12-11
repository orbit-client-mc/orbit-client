package me.hazch.pvpclient.performance.mixin.texture;

import me.hazch.pvpclient.performance.texture.Mipmaps;
import net.minecraft.client.render.texture.TextureUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

/** Mipmaps from tables instead of {@code Math.pow} per pixel, same pixels: see {@link Mipmaps}. */
@Mixin(TextureUtil.class)
abstract class MipmapsMixin {

	/**
	 * @author hazch
	 * @reason the gamma blend was close to half of a 256x resource pack reload; the result is unchanged
	 */
	@Overwrite
	public static int[][] generateMipmaps(int mipmaps, int width, int[][] pixels) {
		return Mipmaps.generate(mipmaps, width, pixels);
	}
}
