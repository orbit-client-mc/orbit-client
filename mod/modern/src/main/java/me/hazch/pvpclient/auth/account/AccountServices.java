package me.hazch.pvpclient.auth.account;

import java.util.concurrent.CompletableFuture;

import com.mojang.authlib.exceptions.AuthenticationException;
import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.minecraft.UserApiService.UserProperties;
import com.mojang.authlib.services.FriendsService;
import com.mojang.authlib.services.ProfileResult;
import com.mojang.realmsclient.client.RealmsClient;
import com.mojang.realmsclient.gui.RealmsDataFetcher;
import me.hazch.pvpclient.mixin.AccountMinecraftAccessor;
import me.hazch.pvpclient.mixin.AccountRealmsAvailabilityAccessor;
import me.hazch.pvpclient.mixin.AccountRealmsClientAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.gui.screens.social.RemoteFriendListUpdateHandler;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.chat.report.ReportEnvironment;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;
import net.minecraft.client.telemetry.ClientTelemetryManager;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * An account and what the game fetches for it at start-up (profile, account properties), ready to replace the one
 * in use. {@link #prepare} does the network calls off the client thread; {@link #install} then rebuilds, on the
 * client thread, everything the game made from the old account: chat signing keys, account API, reports, friends
 * and presence, telemetry and Realms.
 */
record AccountServices(User user, CompletableFuture<ProfileResult> profile, UserApiService api,
		CompletableFuture<UserProperties> properties) {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Auth");

	/** Blocks on the network: call it from a background thread. Never throws for a service that is down. */
	static AccountServices prepare(Minecraft minecraft, User user) {
		if (minecraft.isOfflineDeveloperMode()) {
			// What the game itself uses when started this way.
			return new AccountServices(user, CompletableFuture.completedFuture(null), UserApiService.OFFLINE,
				CompletableFuture.completedFuture(UserApiService.OFFLINE_PROPERTIES));
		}
		UserApiService api = ServicesDiscovery.get().createUserApiService(user.getAccessToken());
		return new AccountServices(user, CompletableFuture.completedFuture(fetchProfile(minecraft, user)), api,
			CompletableFuture.completedFuture(fetchProperties(api)));
	}

	private static ProfileResult fetchProfile(Minecraft minecraft, User user) {
		try {
			return minecraft.services().sessionService().fetchProfile(user.getProfileId(), true);
		} catch (RuntimeException e) {
			LOGGER.warn("Could not fetch the profile of {}: {}", user.getName(), e.getClass().getSimpleName());
			return null;
		}
	}

	private static UserProperties fetchProperties(UserApiService api) {
		try {
			return api.fetchProperties();
		} catch (AuthenticationException | RuntimeException e) {
			LOGGER.warn("Could not fetch the account's properties: {}", e.getClass().getSimpleName());
			return UserApiService.OFFLINE_PROPERTIES;
		}
	}

	/**
	 * Client thread, never while connected: makes this the account the game plays with. What can fail is built
	 * before anything of the old account is touched, so a failure leaves the game as it was.
	 */
	void install(Minecraft minecraft) {
		AccountMinecraftAccessor game = (AccountMinecraftAccessor) minecraft;
		FriendsService friends = ServicesDiscovery.get().createFriendsService(user.getAccessToken());
		RemoteFriendListUpdateHandler updater = new RemoteFriendListUpdateHandler(friends, minecraft);
		ProfileKeyPairManager keys = minecraft.isOfflineDeveloperMode()
			? ProfileKeyPairManager.EMPTY_KEY_MANAGER
			: ProfileKeyPairManager.create(api, user, minecraft.gameDirectory.toPath());
		ReportingContext reporting = ReportingContext.create(ReportEnvironment.local(), api);

		retire(minecraft, game);
		game.pvpclient$setUser(user);
		game.pvpclient$setProfileFuture(profile);
		game.pvpclient$setUserApiService(api);
		game.pvpclient$setUserPropertiesFuture(properties);
		game.pvpclient$setProfileKeyPairManager(keys);
		game.pvpclient$setReportingContext(reporting);
		// After the account's properties: the social manager reads its flags from the game when built.
		PlayerSocialManager social = new PlayerSocialManager(minecraft, api, friends, updater);
		game.pvpclient$setFriendListUpdater(updater);
		game.pvpclient$setPlayerSocialManager(social);
		if (social.isFriendListEnabled()) {
			updater.start();
		}
		game.pvpclient$setTelemetryManager(new ClientTelemetryManager(minecraft, api, user));
		AccountRealmsClientAccessor.pvpclient$setInstance(null);
		AccountRealmsAvailabilityAccessor.pvpclient$setCheck(null);
		game.pvpclient$setRealmsDataFetcher(new RealmsDataFetcher(RealmsClient.getOrCreate(minecraft)));
	}

	/** The old account goes offline for its friends, and its background updates stop. */
	private static void retire(Minecraft minecraft, AccountMinecraftAccessor game) {
		minecraft.getPlayerSocialManager().getPresenceHandler().sendOfflinePresence();
		game.pvpclient$friendListUpdater().close();
		minecraft.getTelemetryManager().close();
	}

	/** Never prints the account's token. */
	@Override
	public String toString() {
		return "AccountServices[user=" + user.getName() + "]";
	}
}
