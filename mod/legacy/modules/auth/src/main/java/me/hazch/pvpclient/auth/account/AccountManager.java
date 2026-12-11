package me.hazch.pvpclient.auth.account;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;

import me.hazch.pvpclient.auth.msa.AuthException;
import me.hazch.pvpclient.auth.msa.DeviceCode;
import me.hazch.pvpclient.auth.msa.MinecraftSession;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The account the client plays with. Logins run on a background executor; the UI only reads {@link #state()}.
 * A successful login is handed to the {@link SessionTarget}, which swaps the game session without a restart.
 */
public final class AccountManager {

	/** What the account screen shows. Immutable; replaced on every change. */
	public sealed interface State {
		record NotConfigured() implements State {
		}

		record Offline() implements State {
		}

		record Working() implements State {
		}

		record Waiting(DeviceCode code) implements State {
		}

		record LoggedIn(String username) implements State {
		}

		record Failed(String message) implements State {
		}
	}

	/** {@code MicrosoftLogin} as seen by the manager, so tests need no network. */
	public interface LoginFlow {
		Optional<MinecraftSession> resume() throws AuthException;

		MinecraftSession login() throws AuthException;

		void forget() throws AuthException;
	}

	/** Where sessions go: the running game. */
	public interface SessionTarget {
		void apply(MinecraftSession session);

		void restoreOffline();
	}

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Auth");

	private final LoginFlow flow;
	private final Executor executor;
	private final SessionTarget target;
	private volatile State state;

	/** @param flowFactory builds the login flow given the callback that receives device codes */
	public AccountManager(Function<Consumer<DeviceCode>, LoginFlow> flowFactory, Executor executor, SessionTarget target) {
		this.flow = flowFactory.apply(code -> state = new State.Waiting(code));
		this.executor = Objects.requireNonNull(executor, "executor");
		this.target = Objects.requireNonNull(target, "target");
		this.state = new State.Offline();
	}

	private AccountManager() {
		this.flow = null;
		this.executor = Runnable::run;
		this.target = null;
		this.state = new State.NotConfigured();
	}

	/** Used when no Microsoft client ID is configured: every action is a no-op. */
	public static AccountManager unconfigured() {
		return new AccountManager();
	}

	public State state() {
		return state;
	}

	public boolean isBusy() {
		return state instanceof State.Working || state instanceof State.Waiting;
	}

	/** Silent login with the stored refresh token, if any (start-up). */
	public void resume() {
		if (flow == null || isBusy()) {
			return;
		}
		state = new State.Working();
		executor.execute(() -> {
			try {
				Optional<MinecraftSession> session = flow.resume();
				if (session.isPresent()) {
					switchTo(session.get());
				} else {
					state = new State.Offline();
				}
			} catch (AuthException e) {
				LOGGER.warn("Saved Microsoft login could not be restored: {}", e.getMessage());
				state = new State.Offline();
			}
		});
	}

	/** Interactive login: stored token first, otherwise a device code shown on the account screen. */
	public void login() {
		if (flow == null || isBusy()) {
			return;
		}
		state = new State.Working();
		executor.execute(() -> {
			try {
				switchTo(flow.login());
			} catch (AuthException e) {
				LOGGER.warn("Microsoft login failed: {}", e.getMessage());
				state = new State.Failed(e.getMessage());
			}
		});
	}

	public void logout() {
		if (flow == null || isBusy()) {
			return;
		}
		try {
			flow.forget();
		} catch (AuthException e) {
			LOGGER.warn("Could not remove the saved login: {}", e.getMessage());
		}
		target.restoreOffline();
		state = new State.Offline();
	}

	private void switchTo(MinecraftSession session) {
		target.apply(session);
		state = new State.LoggedIn(session.username());
		LOGGER.info("Playing as {} (Microsoft account)", session.username());
	}
}
