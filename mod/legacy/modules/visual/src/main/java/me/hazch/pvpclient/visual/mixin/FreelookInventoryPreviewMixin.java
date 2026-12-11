package me.hazch.pvpclient.visual.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.visual.freelook.OwnNameTag;
import net.minecraft.client.gui.screen.game.inventory.SurvivalInventoryScreen;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The player's figure in the inventory (survival and creative) is the player itself drawn again: it must not get
 * the freelook name tag, since freelook that was toggled on stays on with the inventory open.
 */
@Mixin(SurvivalInventoryScreen.class)
abstract class FreelookInventoryPreviewMixin {

	@WrapOperation(method = "renderEntity", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/render/entity/EntityRenderDispatcher;render(Lnet/minecraft/entity/Entity;DDDFF)Z"))
	private static boolean pvpclient$noTagOnPreview(EntityRenderDispatcher dispatcher, Entity entity, double x, double y,
			double z, float yaw, float tickDelta, Operation<Boolean> original) {
		OwnNameTag.beginPreview();
		try {
			return original.call(dispatcher, entity, x, y, z, yaw, tickDelta);
		} finally {
			OwnNameTag.endPreview();
		}
	}
}
