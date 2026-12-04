package me.hazch.pvpclient.auth;

import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import me.hazch.pvpclient.auth.account.AccountManager;
import me.hazch.pvpclient.auth.account.GameSessionTarget;
import me.hazch.pvpclient.auth.msa.MicrosoftLogin;
import me.hazch.pvpclient.auth.msa.MsaClient;
import me.hazch.pvpclient.auth.msa.MsaEndpoints;
import me.hazch.pvpclient.auth.store.RefreshTokenStore;
import me.hazch.pvpclient.core.module.ClientModule;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Microsoft account login from the title screen, switching the session without a restart. The client ID
 * comes with the jar ({@code -Dpvpclient.msaClientId} replaces it); the refresh token is kept in
 * {@code ~/.pvpclient/account.json}.
 */
public final class AuthModule implements ClientModule {

	public static final String CLIENT_ID_PROPERTY = "pvpclient.msaClientId";

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Auth");
	private static final Path STORE = Path.of(System.getProperty("user.home"), ".pvpclient", "account.json");

	private static volatile AccountManager accounts = AccountManager.unconfigured();

	public static AccountManager accounts() {
		return accounts;
	}

	@Override
	public String id() {
		return "auth";
	}

	@Override
	public void initialize() {
		String clientId = MsaClientId.resolve(System.getProperty(CLIENT_ID_PROPERTY), MsaClientId.bundled());
		if (clientId.isEmpty()) {
			LOGGER.info("Auth active: Microsoft login off (no client ID in the jar and no {})", CLIENT_ID_PROPERTY);
			return;
		}
		MsaClient client = new MsaClient(clientId, MsaEndpoints.PRODUCTION);
		RefreshTokenStore store = new RefreshTokenStore(STORE);
		accounts = new AccountManager(prompt -> new MicrosoftLogin(client, store, prompt, Thread::sleep),
			loginExecutor(), new GameSessionTarget());
		LOGGER.info("Auth active: Microsoft login on");
	}

	private static ExecutorService loginExecutor() {
		return Executors.newSingleThreadExecutor(task -> {
			Thread thread = new Thread(task, "PvPClient Login");
			thread.setDaemon(true);
			return thread;
		});
	}
}
