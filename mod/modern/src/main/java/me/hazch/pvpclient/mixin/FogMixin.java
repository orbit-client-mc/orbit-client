package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import me.hazch.pvpclient.visual.fog.Fog;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import net.minecraft.client.renderer.fog.environment.FogEnvironment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The fog card's distances. The game picks the first fog that applies (lava, powder snow, blindness, darkness, water,
 * then the open air) and sets the render-distance fog after it, so the open air is noted on the way and the fog is
 * changed once it is complete.
 */
@Mixin(FogRenderer.class)
abstract class FogMixin {
	@Unique
	private static final int BLOCKS_PER_CHUNK = 16;

	@WrapOperation(method = "setupFog", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/renderer/fog/environment/FogEnvironment;setupFog(Lnet/minecraft/client/renderer/fog/FogData;Lnet/minecraft/client/Camera;Lnet/minecraft/client/multiplayer/ClientLevel;FLnet/minecraft/client/DeltaTracker;)V"))
	private void pvpclient$noteTheOpenAir(FogEnvironment environment, FogData fog, Camera camera, ClientLevel level,
			float renderDistance, DeltaTracker deltaTracker, Operation<Void> original,
			@Share("openAir") LocalBooleanRef openAir) {
		openAir.set(environment instanceof AtmosphericFogEnvironment);
		original.call(environment, fog, camera, level, renderDistance, deltaTracker);
	}

	@ModifyReturnValue(method = "setupFog", at = @At("RETURN"))
	private FogData pvpclient$applyTheFogCard(FogData fog, Camera camera, int renderDistanceInChunks,
			DeltaTracker deltaTracker, float darkenWorldAmount, ClientLevel level,
			@Share("openAir") LocalBooleanRef openAir) {
		if (openAir.get()) {
			Fog.applyToOpenAir(fog, renderDistanceInChunks * BLOCKS_PER_CHUNK);
		}
		return fog;
	}
}
