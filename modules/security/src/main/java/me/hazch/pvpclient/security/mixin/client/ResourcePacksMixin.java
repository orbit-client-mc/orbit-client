package me.hazch.pvpclient.security.mixin.client;

import java.io.File;
import java.net.Proxy;
import java.util.Map;

import com.google.common.util.concurrent.ListenableFuture;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import me.hazch.pvpclient.security.pack.ServerPacks;
import net.minecraft.client.resource.pack.ResourcePacks;
import net.minecraft.util.ProgressListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Routes server resource pack downloads through {@link ServerPacks}: timeouts, SHA-1 verification of the
 * downloaded file and no {@code X-Minecraft-*} identity headers (the {@code headers} argument is dropped).
 */
@Mixin(ResourcePacks.class)
abstract class ResourcePacksMixin {

	@WrapOperation(
		method = "downloadServerPack",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/util/HttpUtil;downloadServerResourcePack(Ljava/io/File;Ljava/lang/String;Ljava/util/Map;ILnet/minecraft/util/ProgressListener;Ljava/net/Proxy;)Lcom/google/common/util/concurrent/ListenableFuture;"
		)
	)
	private ListenableFuture<Object> pvpclient$safeDownload(File file, String url, Map<String, String> headers, int maxBytes,
		ProgressListener listener, Proxy proxy, Operation<ListenableFuture<Object>> original,
		@Local(argsOnly = true, ordinal = 1) String hash) {
		return ServerPacks.download(file, url, hash, maxBytes, listener, proxy);
	}
}
