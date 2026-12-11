package me.hazch.pvpclient.brand.mixin;

import java.io.InputStream;
import me.hazch.pvpclient.brand.AnimatedSplash;
import net.minecraft.client.resource.pack.BuiltInResourcePack;
import net.minecraft.client.resource.pack.CustomResourcePack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Loading looks up and reads thousands of files in the game's assets and the resource packs (zip or folder); each
 * one is a chance to keep the window responsive while the animated loading screen runs. Does nothing otherwise.
 */
@Mixin({BuiltInResourcePack.class, CustomResourcePack.class})
abstract class ResourcePackMixin {

	@Inject(method = "getResource", at = @At("HEAD"))
	private void pvpclient$readWindowMessagesOnRead(CallbackInfoReturnable<InputStream> cir) {
		AnimatedSplash.pumpWindowMessages();
	}

	@Inject(method = "hasResource", at = @At("HEAD"))
	private void pvpclient$readWindowMessagesOnLookup(CallbackInfoReturnable<Boolean> cir) {
		AnimatedSplash.pumpWindowMessages();
	}
}
