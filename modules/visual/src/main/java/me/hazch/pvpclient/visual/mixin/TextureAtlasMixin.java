package me.hazch.pvpclient.visual.mixin;

import me.hazch.pvpclient.visual.texture.Anisotropy;
import net.minecraft.client.render.texture.TextureAtlas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A reload re-creates the atlas texture, dropping its anisotropic filtering. */
@Mixin(TextureAtlas.class)
abstract class TextureAtlasMixin {

	@Inject(method = "loadAndStitch", at = @At("TAIL"))
	private void pvpclient$reapplyAnisotropy(CallbackInfo ci) {
		Anisotropy.markDirty();
	}
}
