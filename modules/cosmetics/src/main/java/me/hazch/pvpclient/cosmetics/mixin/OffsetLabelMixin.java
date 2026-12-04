package me.hazch.pvpclient.cosmetics.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.core.render.LabelBadges;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Marks the name tag itself. A player's renderer reaches this method only for the name; it draws the score below
 * the name by calling the inner method directly.
 */
@Mixin(EntityRenderer.class)
abstract class OffsetLabelMixin {

	@SuppressWarnings("rawtypes")
	@WrapOperation(
		method = "renderNameTag(Lnet/minecraft/entity/Entity;DDDLjava/lang/String;FD)V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/render/entity/EntityRenderer;renderNameTag(Lnet/minecraft/entity/Entity;Ljava/lang/String;DDDI)V")
	)
	private void pvpclient$markName(EntityRenderer renderer, Entity entity, String name, double dx, double dy,
			double dz, int distance, Operation<Void> original) {
		LabelBadges.beginName(entity);
		try {
			original.call(renderer, entity, name, dx, dy, dz, distance);
		} finally {
			LabelBadges.endName();
		}
	}
}
