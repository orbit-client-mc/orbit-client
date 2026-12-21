package me.hazch.pvpclient.auth.account;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executor;

import com.mojang.util.UndashedUuid;
import me.hazch.pvpclient.auth.msa.MinecraftSession;
import me.hazch.pvpclient.auth.ui.AccountScreen;
import me.hazch.pvpclient.mixin.AccountMinecraftAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Swaps the running game's account. The account's services are fetched on the login thread; the swap itself runs on
 * the client thread and only on the title, multiplayer or account screen with no connection. A login that ends at
 * any other moment (it can take minutes) waits until the player is back on one of those screens.
 */
public final class GameSessionTarget implements AccountManager.SessionTarget {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Auth");

	private final Executor loginExecutor;
	/** Client thread only. */
	private User launchUser;
	/** Client thread only: an account ready to install once the player is back in the menus. */
	private AccountServices pending;
	/** Client thread only: the title screen still shows the friends, Realms and multiplayer state of the old account. */
	private boolean isTitleStale;

	/** @param loginExecutor the login thread, so a sign-out and a later login are installed in the order made */
	public GameSessionTarget(Executor loginExecutor) {
		this.loginExecutor = Objects.requireNonNull(loginExecutor, "loginExecutor");
	}

	/** Called on the login thread. */
	@Override
	public void apply(MinecraftSession session) {
		Minecraft minecraft = Minecraft.getInstance();
		User user = new User(session.username(), UndashedUuid.fromStringLenient(session.uuid()), session.accessToken(),
			Optional.empty(), Optional.empty());
		AccountServices prepared = AccountServices.prepare(minecraft, user);
		minecraft.execute(() -> offer(minecraft, prepared));
	}

	/** Called on the client thread: back to the account the game was started with. */
	@Override
	public void restoreOffline() {
		Minecraft minecraft = Minecraft.getInstance();
		pending = null;
		User launch = launchUser;
		if (launch == null) {
			return;
		}
		loginExecutor.execute(() -> {
			AccountServices prepared = AccountServices.prepare(minecraft, launch);
			minecraft.execute(() -> offer(minecraft, prepared));
		});
	}

	/** Client thread: a menu where the account may change was shown; installs a login that was waiting. */
	public void onMenuShown(Minecraft minecraft) {
		if (pending != null && canSwitchNow(minecraft)) {
			AccountServices waiting = pending;
			pending = null;
			install(minecraft, waiting);
		}
	}

	private void offer(Minecraft minecraft, AccountServices prepared) {
		if (canSwitchNow(minecraft)) {
			pending = null;
			install(minecraft, prepared);
		} else {
			pending = prepared;
		}
	}

	private void install(Minecraft minecraft, AccountServices prepared) {
		if (launchUser == null) {
			launchUser = minecraft.getUser();
		}
		try {
			prepared.install(minecraft);
			isTitleStale = true;
		} catch (RuntimeException e) {
			LOGGER.error("Could not switch the game to {}", prepared.user().getName(), e);
		}
	}

	/** Client thread: true once after an account change, when the title screen should be made again. */
	public boolean takeStaleTitle() {
		boolean stale = isTitleStale;
		isTitleStale = false;
		return stale;
	}

	/** Never in a world, on a server or while connecting: the session there was opened with the old account. */
	public static boolean canSwitchNow(Minecraft minecraft) {
		if (minecraft.level != null || minecraft.getConnection() != null
				|| ((AccountMinecraftAccessor) minecraft).pvpclient$pendingConnection() != null) {
			return false;
		}
		Screen screen = minecraft.gui.screen();
		return screen instanceof TitleScreen || screen instanceof JoinMultiplayerScreen || screen instanceof AccountScreen;
	}
}
