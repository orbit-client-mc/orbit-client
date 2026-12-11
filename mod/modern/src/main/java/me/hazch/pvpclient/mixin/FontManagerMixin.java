package me.hazch.pvpclient.mixin;

import me.hazch.pvpclient.nametags.NameTagRendering;
import net.minecraft.client.gui.font.FontManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cached name tags point at glyphs, which are rebuilt on resource reloads and font option changes. */
@Mixin(FontManager.class)
abstract class FontManagerMixin {
	// All three: with the default of one, losing the reload hook would go unnoticed.
	@Inject(method = {"apply", "updateOptions", "close"}, at = @At("TAIL"), require = 3)
	private void pvpclient$dropCachedText(CallbackInfo info) {
		NameTagRendering.invalidate();
	}
}
