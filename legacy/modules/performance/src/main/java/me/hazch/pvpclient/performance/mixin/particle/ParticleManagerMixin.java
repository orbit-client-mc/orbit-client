package me.hazch.pvpclient.performance.mixin.particle;

import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import com.llamalad7.mixinextras.injector.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.performance.render.ParticleCulling;
import net.minecraft.client.ParticleManager;
import net.minecraft.client.entity.particle.Particle;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ParticleManager.class)
abstract class ParticleManagerMixin {

	/**
	 * {@code ArrayList.removeAll(list)} is quadratic: with thousands of particles (crits, explosions) dying
	 * in the same tick, removal cost thousands of times more than the tick itself. Same result, linear time.
	 */
	@WrapOperation(
		method = "tickParticles(Ljava/util/List;)V",
		at = @At(value = "INVOKE", target = "Ljava/util/List;removeAll(Ljava/util/Collection;)Z", remap = false)
	)
	private boolean pvpclient$removeDeadInLinearTime(List<?> particles, Collection<?> dead, Operation<Boolean> original) {
		if (dead.isEmpty()) {
			return false;
		}
		Set<Object> deadSet = Collections.newSetFromMap(new IdentityHashMap<>(dead.size() * 2));
		deadSet.addAll(dead);
		return particles.removeIf(deadSet::contains);
	}

	/** Frustum culling (see {@link ParticleCulling}); a condition wrapper allocates nothing per particle. */
	@WrapWithCondition(
		method = "render(Lnet/minecraft/entity/Entity;F)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/particle/Particle;render(Lnet/minecraft/client/render/vertex/BufferBuilder;Lnet/minecraft/entity/Entity;FFFFFF)V")
	)
	private boolean pvpclient$cullOffscreen(Particle particle, BufferBuilder buffer, Entity camera, float tickDelta,
		float dx, float dz, float dy, float forwards, float sideways) {
		return ParticleCulling.isVisible(particle);
	}
}
