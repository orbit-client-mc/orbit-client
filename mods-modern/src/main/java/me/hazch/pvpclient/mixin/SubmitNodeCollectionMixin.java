package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.nametags.NameTagRendering;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SubmitNodeCollection.class)
abstract class SubmitNodeCollectionMixin {
	// One text for the see-through pass and the normal one, and one more when the name has no background.
	@WrapOperation(method = "submitNameTag", require = 1, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/network/chat/Component;getVisualOrderText()Lnet/minecraft/util/FormattedCharSequence;"))
	private FormattedCharSequence pvpclient$tagName(Component name, Operation<FormattedCharSequence> original) {
		return NameTagRendering.tagged(name, original.call(name));
	}
}
