package me.hazch.pvpclient.mixin;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.services.MinecraftServicesDiscoveryService;
import me.hazch.pvpclient.auth.account.ServicesDiscovery;
import net.minecraft.client.Minecraft;
import net.minecraft.client.main.GameConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps the game's Minecraft services discovery, a local of its constructor, so a switched account gets its
 * services from the same one (same environment, no second discovery request).
 */
@Mixin(Minecraft.class)
abstract class AccountDiscoveryMixin {

	@Inject(method = "createUserApiService", at = @At("HEAD"))
	private static void pvpclient$keepDiscovery(MinecraftServicesDiscoveryService discovery, GameConfig config,
			CallbackInfoReturnable<UserApiService> cir) {
		ServicesDiscovery.remember(discovery);
	}
}
