package me.hazch.pvpclient.performance.mixin.particle;

import java.util.List;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.entity.particle.Particle;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * In 1.8.9 every particle is an entity, so each particle searched nearby entities for collision boxes on
 * every move. Particles now only collide with blocks, as in 1.9+.
 */
@Mixin(World.class)
abstract class WorldMixin {

	@WrapOperation(
		method = "getCollisions",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;getEntities(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/Box;)Ljava/util/List;")
	)
	private List<Entity> pvpclient$particlesIgnoreEntities(World world, Entity exclude, Box bounds, Operation<List<Entity>> original) {
		return exclude instanceof Particle ? List.of() : original.call(world, exclude, bounds);
	}
}
