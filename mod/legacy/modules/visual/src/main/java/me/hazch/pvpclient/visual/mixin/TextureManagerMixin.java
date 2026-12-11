package me.hazch.pvpclient.visual.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import me.hazch.pvpclient.visual.text.FontFilter;
import net.minecraft.client.render.texture.Texture;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.resource.Identifier;
import net.minecraft.client.resource.manager.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sets the font pages' filtering as they are bound (see {@link FontFilter}). */
@Mixin(TextureManager.class)
abstract class TextureManagerMixin {

	@WrapOperation(
		method = "bind",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/texture/TextureUtil;bind(I)V")
	)
	private void pvpclient$filterFont(int glId, Operation<Void> original, @Local(argsOnly = true) Identifier location) {
		original.call(glId);
		FontFilter.onBind(location, glId);
	}

	@Inject(method = "close", at = @At("HEAD"))
	private void pvpclient$forgetClosed(Identifier location, CallbackInfo ci) {
		Texture texture = ((TextureManager) (Object) this).get(location);
		if (texture != null) {
			FontFilter.forget(texture.getGlId());
		}
	}

	@Inject(method = "reload", at = @At("HEAD"))
	private void pvpclient$forgetFilters(ResourceManager resourceManager, CallbackInfo ci) {
		FontFilter.reset();
	}
}
