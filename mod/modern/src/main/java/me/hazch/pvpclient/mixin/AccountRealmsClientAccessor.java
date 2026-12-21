package me.hazch.pvpclient.mixin;

import com.mojang.realmsclient.client.RealmsClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The Realms client is made once with the account's session; the account switcher drops it so the next is new. */
@Mixin(RealmsClient.class)
public interface AccountRealmsClientAccessor {

	@Accessor("realmsClientInstance")
	static void pvpclient$setInstance(RealmsClient client) {
		throw new AssertionError("Mixin accessor not applied");
	}
}
