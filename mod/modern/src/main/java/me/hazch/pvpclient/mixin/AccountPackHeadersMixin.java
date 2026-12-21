package me.hazch.pvpclient.mixin;

import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Server resource packs are downloaded with the player's name and UUID in the headers, taken from the account the
 * game started with. After an account switch they must name the account in use.
 */
@Mixin(targets = "net.minecraft.client.resources.server.DownloadedPackSource$4")
abstract class AccountPackHeadersMixin {

	@Redirect(method = "createDownloadHeaders",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/User;getName()Ljava/lang/String;"))
	private String pvpclient$currentName(User startUser) {
		return Minecraft.getInstance().getUser().getName();
	}

	@Redirect(method = "createDownloadHeaders",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/User;getProfileId()Ljava/util/UUID;"))
	private UUID pvpclient$currentId(User startUser) {
		return Minecraft.getInstance().getUser().getProfileId();
	}
}
