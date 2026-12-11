package me.hazch.pvpclient.gui.mixin;

import me.hazch.pvpclient.core.lang.KeyNames;
import net.minecraft.client.resource.language.I18n;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The Controls screen shows a binding's name and category through the game's translation; the client's bindings are
 * registered under fixed Spanish names (the id {@code options.txt} saves), so those are shown in the client's language.
 */
@Mixin(I18n.class)
abstract class I18nMixin {

	@Inject(method = "translate", at = @At("HEAD"), cancellable = true)
	private static void pvpclient$clientKeyNames(String key, Object[] args, CallbackInfoReturnable<String> info) {
		String shown = KeyNames.display(key);
		if (shown != null) {
			info.setReturnValue(shown);
		}
	}
}
