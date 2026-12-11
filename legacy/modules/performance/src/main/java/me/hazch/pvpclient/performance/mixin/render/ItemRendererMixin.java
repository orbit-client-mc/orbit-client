package me.hazch.pvpclient.performance.mixin.render;

import me.hazch.pvpclient.performance.render.ItemModels;
import me.hazch.pvpclient.performance.texture.AnimatedItems;
import net.minecraft.client.render.entity.ItemRenderer;
import net.minecraft.client.render.model.block.BakedModel;
import net.minecraft.client.resource.manager.ResourceManager;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Item models replayed from display lists, see {@link ItemModels}. */
@Mixin(ItemRenderer.class)
abstract class ItemRendererMixin {

	/** The colour of the item's own pass; the glint passes draw the same model in the glint's colour. */
	private static final int OWN_COLOURS = -1;

	/** Every item model goes through here: the item itself ({@code color} -1) and both glint passes. */
	@Inject(method = "render(Lnet/minecraft/client/render/model/block/BakedModel;ILnet/minecraft/item/ItemStack;)V",
		at = @At("HEAD"), cancellable = true)
	private void pvpclient$cachedModel(BakedModel model, int color, ItemStack item, CallbackInfo ci) {
		if (color == OWN_COLOURS) {
			AnimatedItems.drawn(model);
		}
		if (ItemModels.render(model, color, item)) {
			ci.cancel();
		}
	}

	/** Runs after the model manager rebaked the models: the old lists belong to models nobody draws any more. */
	@Inject(method = "reload", at = @At("TAIL"))
	private void pvpclient$forgetModels(ResourceManager resourceManager, CallbackInfo ci) {
		ItemModels.clear();
		AnimatedItems.clear();
	}
}
