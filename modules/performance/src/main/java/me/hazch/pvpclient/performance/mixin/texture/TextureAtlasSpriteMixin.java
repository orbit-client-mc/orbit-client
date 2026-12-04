package me.hazch.pvpclient.performance.mixin.texture;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.performance.texture.AnimatedItems;
import me.hazch.pvpclient.performance.texture.LazySprite;
import net.minecraft.client.render.texture.TextureAtlasSprite;
import net.minecraft.client.render.texture.TextureUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Lets an item sprite's frame upload wait until the item is drawn, see {@link AnimatedItems}. */
@Mixin(TextureAtlasSprite.class)
abstract class TextureAtlasSpriteMixin implements LazySprite {

	private static final String UPLOAD = "Lnet/minecraft/client/render/texture/TextureUtil;upload([[IIIIIZZ)V";

	@Shadow
	protected int x;
	@Shadow
	protected int y;
	@Shadow
	protected int width;
	@Shadow
	protected int height;

	@Unique
	private boolean pvpclient$lazy;
	@Unique
	private int pvpclient$lastDrawnTick = Integer.MIN_VALUE / 2;
	/** The mip levels vanilla wanted to upload last, or null. */
	@Unique
	private int[][] pvpclient$pending;

	/** Both of vanilla's uploads: a frame change, and the blended image of an interpolated animation. */
	@WrapOperation(method = {"tick", "animatePrismarine"}, at = @At(value = "INVOKE", target = UPLOAD))
	private void pvpclient$uploadWhenSeen(int[][] mipmaps, int width, int height, int x, int y, boolean blur,
		boolean clamp, Operation<Void> original) {
		if (AnimatedItems.mayWait(this)) {
			pvpclient$pending = mipmaps;
			return;
		}
		pvpclient$pending = null;
		original.call(mipmaps, width, height, x, y, blur, clamp);
	}

	@Override
	public boolean pvpclient$isLazy() {
		return pvpclient$lazy;
	}

	@Override
	public void pvpclient$setLazy(boolean lazy) {
		pvpclient$lazy = lazy;
	}

	@Override
	public int pvpclient$lastDrawnTick() {
		return pvpclient$lastDrawnTick;
	}

	@Override
	public void pvpclient$setLastDrawnTick(int tick) {
		pvpclient$lastDrawnTick = tick;
	}

	@Override
	public boolean pvpclient$hasPending() {
		return pvpclient$pending != null;
	}

	@Override
	public void pvpclient$uploadPending() {
		int[][] mipmaps = pvpclient$pending;
		if (mipmaps != null) {
			pvpclient$pending = null;
			TextureUtil.upload(mipmaps, width, height, x, y, false, false);
		}
	}
}
