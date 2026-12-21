package me.hazch.pvpclient.mixin;

import java.util.concurrent.CompletableFuture;

import com.mojang.realmsclient.RealmsAvailability;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whether Realms can be used is checked once per account; the account switcher drops the answer. */
@Mixin(RealmsAvailability.class)
public interface AccountRealmsAvailabilityAccessor {

	@Accessor("future")
	static void pvpclient$setCheck(CompletableFuture<RealmsAvailability.Result> check) {
		throw new AssertionError("Mixin accessor not applied");
	}
}
