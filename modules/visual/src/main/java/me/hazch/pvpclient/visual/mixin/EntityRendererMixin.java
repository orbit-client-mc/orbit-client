package me.hazch.pvpclient.visual.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import me.hazch.pvpclient.visual.text.LabelZoom;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Vanilla's own name tag drawing (used when batched name tags are off or cannot reproduce a label): scales the
 * label up with distance. The batched path asks {@code LabelScaling} for the same factor.
 */
@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {

	/** The middle of a label's 8 px line, so it grows evenly up and down and stacked hologram lines share the overlap. */
	private static final float LINE_MIDDLE = 3.5F;

	@Shadow
	@Final
	protected EntityRenderDispatcher dispatcher;

	@WrapOperation(
		method = "renderNameTag(Lnet/minecraft/entity/Entity;Ljava/lang/String;DDDI)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/platform/GlStateManager;scalef(FFF)V")
	)
	private void pvpclient$growWithDistance(float x, float y, float z, Operation<Void> original,
			@Local(argsOnly = true) Entity entity) {
		original.call(x, y, z);
		float factor = LabelZoom.configured(Math.sqrt(entity.squaredDistanceTo(dispatcher.camera)));
		if (factor != 1.0F) {
			GlStateManager.translatef(0.0F, LINE_MIDDLE, 0.0F);
			GlStateManager.scalef(factor, factor, factor);
			GlStateManager.translatef(0.0F, -LINE_MIDDLE, 0.0F);
		}
	}
}
