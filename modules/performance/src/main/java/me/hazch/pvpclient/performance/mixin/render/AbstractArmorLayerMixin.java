package me.hazch.pvpclient.performance.mixin.render;

import me.hazch.pvpclient.performance.render.ArmorTextures;
import net.minecraft.client.render.entity.layer.AbstractArmorLayer;
import net.minecraft.item.ArmorItem;
import net.minecraft.resource.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Armor texture paths are built once per tier and layer instead of with {@code String.format} per piece per frame. */
@Mixin(AbstractArmorLayer.class)
abstract class AbstractArmorLayerMixin {

	@Unique
	private static final ArmorTextures<Identifier> PVPCLIENT$TEXTURES = new ArmorTextures<>(ArmorItem.Tier.values().length, Identifier::new);

	@Inject(method = "getArmorTexture(Lnet/minecraft/item/ArmorItem;ZLjava/lang/String;)Lnet/minecraft/resource/Identifier;",
		at = @At("HEAD"), cancellable = true)
	private void pvpclient$cachedTexture(ArmorItem armor, boolean innerModel, String type, CallbackInfoReturnable<Identifier> cir) {
		ArmorItem.Tier tier = armor.getTier();
		Identifier texture = PVPCLIENT$TEXTURES.get(tier.ordinal(), tier.getKey(), innerModel, type);
		if (texture != null) {
			cir.setReturnValue(texture);
		}
	}
}
