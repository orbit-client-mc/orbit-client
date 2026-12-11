package me.hazch.pvpclient.performance.mixin.texture;

import java.util.List;

import me.hazch.pvpclient.performance.texture.AnimatedItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.texture.TextureAtlas;
import net.minecraft.client.render.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The animation tick of the blocks atlas (the one that holds the items), see {@link AnimatedItems}. */
@Mixin(TextureAtlas.class)
abstract class TextureAtlasMixin {

	@Shadow
	@Final
	private List<TextureAtlasSprite> animatedSprites;

	@Inject(method = "bindAndTick", at = @At("HEAD"))
	private void pvpclient$countTick(CallbackInfo ci) {
		if (isBlocksAtlas()) {
			AnimatedItems.onAtlasTick(animatedSprites);
		}
	}

	@Inject(method = "bindAndTick", at = @At("TAIL"))
	private void pvpclient$catchUpWhenOff(CallbackInfo ci) {
		if (isBlocksAtlas()) {
			AnimatedItems.afterAtlasTick();
		}
	}

	/** New sprites: the item ones are picked again on the next tick. */
	@Inject(method = "loadAndStitch", at = @At("TAIL"))
	private void pvpclient$forgetSprites(CallbackInfo ci) {
		AnimatedItems.clear();
	}

	@Unique
	private boolean isBlocksAtlas() {
		return (Object) this == Minecraft.getInstance().getBlocksAtlas();
	}
}
