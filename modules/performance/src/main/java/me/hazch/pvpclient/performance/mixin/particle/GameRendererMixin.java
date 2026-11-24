package me.hazch.pvpclient.performance.mixin.particle;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import me.hazch.pvpclient.performance.render.ParticleCulling;
import net.minecraft.client.ParticleManager;
import net.minecraft.client.render.Culler;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Hands this frame's terrain frustum to {@link ParticleCulling} while particles render. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {

	@WrapOperation(
		method = "render(IFJ)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/ParticleManager;render(Lnet/minecraft/entity/Entity;F)V")
	)
	private void pvpclient$cullParticles(ParticleManager particles, Entity camera, float tickDelta, Operation<Void> original,
		@Local Culler culler) {
		ParticleCulling.begin(culler);
		try {
			original.call(particles, camera, tickDelta);
		} finally {
			ParticleCulling.end();
		}
	}
}
