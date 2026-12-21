package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import me.hazch.pvpclient.cosmetics.render.CustomCape;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Draws the player's own picture where the game draws a cape. The game keeps deciding whether a cape shows (not
 * invisible, the "Cape" skin option on, no elytra) and how it swings and sits over a chestplate; only what is drawn
 * changes. The skin itself is left alone, so an elytra still takes the account's own cape.
 */
@Mixin(CapeLayer.class)
abstract class CapeLayerMixin {

	@Unique
	private static final String SUBMIT = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;"
		+ "Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V";
	/**
	 * The game only goes on when the skin has a cape. With a custom cape it is given one that always exists; its
	 * texture is never drawn, as the custom cape is submitted in its place.
	 */
	@Unique
	private static final ClientAsset.Texture ANY_CAPE = new ClientAsset.ResourceTexture(
		Identifier.withDefaultNamespace("entity/player/wide/steve"));

	@WrapOperation(method = SUBMIT, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/entity/player/PlayerSkin;cape()Lnet/minecraft/core/ClientAsset$Texture;"))
	private ClientAsset.Texture pvpclient$aCustomCapeCountsAsOne(PlayerSkin skin, Operation<ClientAsset.Texture> original,
			@Local(argsOnly = true) AvatarRenderState state) {
		return CustomCape.on(state) != null ? ANY_CAPE : original.call(skin);
	}

	@WrapOperation(method = SUBMIT, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;III)V"))
	@SuppressWarnings("unchecked")
	private void pvpclient$drawCustomCape(SubmitNodeCollector collector, Model<?> model, Object modelState,
			PoseStack pose, RenderType renderType, int lightCoords, int overlayCoords, int outlineColor,
			Operation<Void> original, @Local(argsOnly = true) AvatarRenderState state) {
		CustomCape cape = CustomCape.on(state);
		if (cape == null) {
			original.call(collector, model, modelState, pose, renderType, lightCoords, overlayCoords, outlineColor);
			return;
		}
		cape.submit((Model<? super AvatarRenderState>) model, state, pose, collector, lightCoords);
	}
}
