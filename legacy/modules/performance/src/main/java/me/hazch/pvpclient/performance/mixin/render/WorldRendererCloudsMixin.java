package me.hazch.pvpclient.performance.mixin.render;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.performance.PerformanceOptions;
import me.hazch.pvpclient.performance.clouds.FancyClouds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.client.render.world.WorldRenderer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.resource.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fancy clouds from a cached display list (see {@link FancyClouds}). */
@Mixin(WorldRenderer.class)
abstract class WorldRendererCloudsMixin {

	@Shadow
	@Final
	private static Identifier CLOUDS_LOCATION;

	@Shadow
	@Final
	private Minecraft minecraft;

	@Shadow
	@Final
	private TextureManager textureManager;

	@Shadow
	private ClientWorld world;

	@Shadow
	private int ticks;

	@Inject(method = "renderFancyClouds(FI)V", at = @At("HEAD"), cancellable = true)
	private void pvpclient$cachedClouds(float tickDelta, int anaglyphPass, CallbackInfo ci) {
		if (ClientConfig.get(PerformanceOptions.CACHED_CLOUDS)) {
			FancyClouds.render(minecraft, world, textureManager, CLOUDS_LOCATION, ticks, tickDelta, anaglyphPass);
			ci.cancel();
		}
	}
}
