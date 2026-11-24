package me.hazch.pvpclient.performance.mixin.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.performance.nametag.NameTagBatch;
import me.hazch.pvpclient.performance.render.NameTags;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cached display names for name tags (see {@link NameTags}) and batched labels (see {@link NameTagBatch}). */
@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {

	@Shadow
	@Final
	protected EntityRenderDispatcher dispatcher;

	@Shadow
	public abstract TextRenderer getTextRenderer();

	@Inject(method = "renderNameTag(Lnet/minecraft/entity/Entity;Ljava/lang/String;DDDI)V", at = @At("HEAD"), cancellable = true)
	private void pvpclient$queueLabel(Entity entity, String name, double dx, double dy, double dz, int distance, CallbackInfo ci) {
		if (NameTagBatch.INSTANCE.add(entity, name, dx, dy, dz, distance, dispatcher, getTextRenderer())) {
			ci.cancel();
		}
	}

	@WrapOperation(
		method = "renderNameTag(Lnet/minecraft/entity/Entity;DDD)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;getDisplayName()Lnet/minecraft/text/Text;")
	)
	private Text pvpclient$cachedDisplayName(Entity entity, Operation<Text> original) {
		return NameTags.displayName(entity, () -> original.call(entity));
	}
}
