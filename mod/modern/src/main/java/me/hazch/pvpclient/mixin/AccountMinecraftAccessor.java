package me.hazch.pvpclient.mixin;

import java.util.concurrent.CompletableFuture;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.minecraft.UserApiService.UserProperties;
import com.mojang.authlib.services.ProfileResult;
import com.mojang.realmsclient.gui.RealmsDataFetcher;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.gui.screens.social.RemoteFriendListUpdateHandler;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;
import net.minecraft.client.telemetry.ClientTelemetryManager;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Lets the account switcher replace the signed-in account and everything the game built from it at start-up
 * (all final fields), so a new account plays without a restart.
 */
@Mixin(Minecraft.class)
public interface AccountMinecraftAccessor {

	@Mutable
	@Accessor("user")
	void pvpclient$setUser(User user);

	@Mutable
	@Accessor("profileFuture")
	void pvpclient$setProfileFuture(CompletableFuture<ProfileResult> profile);

	@Mutable
	@Accessor("userApiService")
	void pvpclient$setUserApiService(UserApiService service);

	@Mutable
	@Accessor("userPropertiesFuture")
	void pvpclient$setUserPropertiesFuture(CompletableFuture<UserProperties> properties);

	@Mutable
	@Accessor("profileKeyPairManager")
	void pvpclient$setProfileKeyPairManager(ProfileKeyPairManager manager);

	@Accessor("reportingContext")
	void pvpclient$setReportingContext(ReportingContext context);

	@Accessor("remoteFriendListUpdateHandler")
	RemoteFriendListUpdateHandler pvpclient$friendListUpdater();

	@Mutable
	@Accessor("remoteFriendListUpdateHandler")
	void pvpclient$setFriendListUpdater(RemoteFriendListUpdateHandler updater);

	@Mutable
	@Accessor("playerSocialManager")
	void pvpclient$setPlayerSocialManager(PlayerSocialManager manager);

	@Mutable
	@Accessor("telemetryManager")
	void pvpclient$setTelemetryManager(ClientTelemetryManager manager);

	@Mutable
	@Accessor("realmsDataFetcher")
	void pvpclient$setRealmsDataFetcher(RealmsDataFetcher fetcher);

	/** A connection still being set up (connect screen); null otherwise. */
	@Accessor("pendingConnection")
	Connection pvpclient$pendingConnection();
}
