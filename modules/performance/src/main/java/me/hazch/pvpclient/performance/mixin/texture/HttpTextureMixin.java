package me.hazch.pvpclient.performance.mixin.texture;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.Proxy;
import java.net.URI;

import me.hazch.pvpclient.core.log.ThrottledLogger;
import me.hazch.pvpclient.performance.texture.TextureDownloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.texture.HttpImageProcessor;
import net.minecraft.client.render.texture.HttpTexture;
import org.apache.logging.log4j.LogManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces vanilla's one-thread-per-texture download with {@link TextureDownloads}. The {@code downloader}
 * field still gets an (unstarted) thread, because vanilla uses it to know a download was already requested.
 */
@Mixin(HttpTexture.class)
abstract class HttpTextureMixin {

	@Unique
	private static final ThrottledLogger PVPCLIENT$LOG = new ThrottledLogger(LogManager.getLogger("PvPClient/Textures"));

	@Shadow
	@Final
	private File file;

	@Shadow
	@Final
	private String url;

	@Shadow
	@Final
	private HttpImageProcessor processor;

	@Shadow
	private Thread downloader;

	@Shadow
	public abstract void setImage(BufferedImage image);

	@Inject(method = "download", at = @At("HEAD"), cancellable = true)
	private void pvpclient$downloadOnPool(CallbackInfo ci) {
		Proxy proxy = Minecraft.getInstance().getNetworkProxy();
		Runnable task = () -> {
			try {
				TextureDownloads.fetch(URI.create(url).toURL(), file, proxy)
					.map(image -> processor == null ? image : processor.process(image))
					.ifPresent(image -> setImage(image));
			} catch (IOException | RuntimeException e) {
				PVPCLIENT$LOG.warn("texture-download", "Couldn't download texture {}: {}", url, e.toString());
			}
		};
		downloader = new Thread(task, "PvPClient Texture Download (queued)");
		TextureDownloads.submit(task);
		ci.cancel();
	}
}
