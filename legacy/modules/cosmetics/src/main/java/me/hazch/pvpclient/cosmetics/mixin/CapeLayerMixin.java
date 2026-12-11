package me.hazch.pvpclient.cosmetics.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import me.hazch.pvpclient.cosmetics.render.CustomCape;
import net.minecraft.client.entity.living.player.ClientPlayerEntity;
import net.minecraft.client.render.entity.layer.CapeLayer;
import net.minecraft.client.render.model.entity.PlayerModel;
import net.minecraft.resource.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Draws the player's own picture where the game draws a cape. The game keeps deciding whether a cape shows (not
 * invisible, the "Cape" skin option on) and how it swings; only which box is drawn, and with what, changes.
 */
@Mixin(CapeLayer.class)
public abstract class CapeLayerMixin {

	@Unique
	private static final String RENDER = "render(Lnet/minecraft/client/entity/living/player/ClientPlayerEntity;FFFFFFF)V";
	/**
	 * The game only goes on when the player has a cape texture, and binds it before drawing. With a custom cape it is
	 * given one that always exists; {@link CustomCape#draw} binds the picture over it.
	 */
	@Unique
	private static final Identifier ANY_TEXTURE = new Identifier("textures/entity/steve.png");

	@WrapOperation(method = RENDER, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/entity/living/player/ClientPlayerEntity;getCapeTextureLocation()Lnet/minecraft/resource/Identifier;"))
	private Identifier pvpclient$aCustomCapeCountsAsOne(ClientPlayerEntity player, Operation<Identifier> original) {
		return CustomCape.on(player) != null ? ANY_TEXTURE : original.call(player);
	}

	@WrapOperation(method = RENDER, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/render/model/entity/PlayerModel;renderCape(F)V"))
	private void pvpclient$drawCustomCape(PlayerModel model, float scale, Operation<Void> original,
			@Local(argsOnly = true) ClientPlayerEntity player) {
		CustomCape cape = CustomCape.on(player);
		if (cape == null) {
			original.call(model, scale);
		} else {
			cape.draw(player.isSneaking(), scale);
		}
	}
}
