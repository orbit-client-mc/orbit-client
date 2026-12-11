package me.hazch.pvpclient.security.mixin.skin;

import java.util.Map;

import com.google.common.cache.LoadingCache;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.security.SecurityLog;
import net.minecraft.client.resource.skin.SkinManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A skull or NPC with a malformed {@code textures} property (bad Base64, JSON or URL) makes authlib throw,
 * which vanilla lets escape into the render thread. Treat it as "no custom skin" instead.
 */
@Mixin(SkinManager.class)
abstract class SkinManagerMixin {

	@WrapOperation(
		method = "getTextures",
		at = @At(value = "INVOKE", target = "Lcom/google/common/cache/LoadingCache;getUnchecked(Ljava/lang/Object;)Ljava/lang/Object;", remap = false)
	)
	private Object pvpclient$ignoreBrokenTextures(LoadingCache<?, ?> cache, Object profile, Operation<Object> original) {
		try {
			return original.call(cache, profile);
		} catch (RuntimeException e) {
			SecurityLog.rejected("skin", "malformed profile textures ({})", e.toString());
			return Map.of();
		}
	}
}
