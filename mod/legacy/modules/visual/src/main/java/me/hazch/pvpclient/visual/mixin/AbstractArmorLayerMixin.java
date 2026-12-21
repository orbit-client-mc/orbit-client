package me.hazch.pvpclient.visual.mixin;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.visual.LegacyVisualOptions;
import net.minecraft.client.render.entity.layer.AbstractArmorLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 1.7: armour flashes red with the player when hurt. */
@Mixin(AbstractArmorLayer.class)
abstract class AbstractArmorLayerMixin {

	@Inject(method = "colorsWhenDamaged", at = @At("HEAD"), cancellable = true)
	private void pvpclient$redWhenHurt(CallbackInfoReturnable<Boolean> cir) {
		if (ClientConfig.get(LegacyVisualOptions.OLD_ANIMATIONS) && ClientConfig.get(LegacyVisualOptions.OLD_ARMOR_DAMAGE)) {
			cir.setReturnValue(true);
		}
	}
}
