package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.visual.freelook.OwnNameTag;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A toggled freelook survives an open inventory: the figure there must not get your name tag. */
@Mixin(InventoryScreen.class)
abstract class FreelookInventoryPreviewMixin {
	@WrapOperation(
		method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;createRenderState(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;"))
	private static EntityRenderState pvpclient$withoutYourName(EntityRenderer<?, ?> renderer, Entity entity,
			float partialTicks, Operation<EntityRenderState> original) {
		OwnNameTag.beginPreview();
		try {
			return original.call(renderer, entity, partialTicks);
		} finally {
			OwnNameTag.endPreview();
		}
	}
}
