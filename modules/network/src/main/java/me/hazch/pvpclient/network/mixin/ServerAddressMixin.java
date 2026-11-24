package me.hazch.pvpclient.network.mixin;

import me.hazch.pvpclient.network.NetworkModule;
import net.minecraft.client.network.ServerAddress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Replaces vanilla's SRV lookup: skips DNS for IP literals, uses explicit timeouts and logs failures instead
 * of silently falling back to port 25565 (see {@link me.hazch.pvpclient.network.srv.JndiSrvLookup}).
 */
@Mixin(ServerAddress.class)
abstract class ServerAddressMixin {

	@Inject(method = "parseAddress", at = @At("HEAD"), cancellable = true)
	private static void pvpclient$resolveSrv(String address, CallbackInfoReturnable<String[]> cir) {
		cir.setReturnValue(NetworkModule.addressResolver().resolve(address));
	}
}
