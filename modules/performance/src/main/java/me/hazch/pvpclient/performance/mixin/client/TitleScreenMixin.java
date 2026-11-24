package me.hazch.pvpclient.performance.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.screen.menu.TitleScreen;
import net.minecraft.client.options.GameOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The Realms client is not shipped with 1.8.9 launchers anymore: every title screen tried to load it and
 * logged a {@code ClassNotFoundException}. Treat the Realms notifications option as off.
 */
@Mixin(TitleScreen.class)
abstract class TitleScreenMixin {

	@WrapOperation(
		method = "init",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/options/GameOptions;getBoolean(Lnet/minecraft/client/options/GameOptions$Option;)Z")
	)
	private boolean pvpclient$noRealmsNotifications(GameOptions options, GameOptions.Option option, Operation<Boolean> original) {
		return option != GameOptions.Option.REALMS_NOTIFICATIONS && original.call(options, option);
	}
}
