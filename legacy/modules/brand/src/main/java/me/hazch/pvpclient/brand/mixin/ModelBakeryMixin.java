package me.hazch.pvpclient.brand.mixin;

import me.hazch.pvpclient.brand.AnimatedSplash;
import net.minecraft.client.render.model.block.ModelBakery;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Baking the block and item models is the longest stretch of loading that reads no files. */
@Mixin(ModelBakery.class)
abstract class ModelBakeryMixin {

	@Inject(method = "bakeModel", at = @At("HEAD"))
	private void pvpclient$readWindowMessages(CallbackInfoReturnable<?> cir) {
		AnimatedSplash.pumpWindowMessages();
	}
}
