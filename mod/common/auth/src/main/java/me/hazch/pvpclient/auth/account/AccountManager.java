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
	private static final String UNEXPECTED_ERROR = "Unexpected error during login; see the log";
	/** No interactive login is running. */
	private static final long NONE = 0;

	private final LoginFlow flow;
	private final Executor executor;
	private final SessionTarget target;
	private volatile State state;
	/** Guards the fields below, and makes cancelling and accepting a login exclude each other. */
	private final Object loginLock = new Object();
	private long lastLogin;
	/** The interactive login whose result may still be used, or {@link #NONE}. */
	private long runningLogin = NONE;
	/** The thread running it, to stop it waiting; null before it starts and once its result is taken. */
	private Thread loginThread;
	private State beforeLogin;

	/** @param flowFactory builds the login flow given the callback that receives device codes */
	public AccountManager(Function<Consumer<DeviceCode>, LoginFlow> flowFactory, Executor executor, SessionTarget target) {
		this.flow = flowFactory.apply(this::showCode);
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
			} catch (RuntimeException | StackOverflowError e) {
				// Never leave the screen stuck on "connecting"; the game keeps the session it has.
				LOGGER.error("Saved Microsoft login could not be restored", e);
				state = new State.Offline();
			}
		});
	}

	/**
	 * Interactive login: stored token first, otherwise a device code shown on the account screen, until the code
	 * expires or {@link #cancelLogin()}.
	 */
	public void login() {
		if (flow == null || isBusy()) {
			return;
		}
		long login;
		synchronized (loginLock) {
			login = ++lastLogin;
			runningLogin = login;
			beforeLogin = state;
			state = new State.Working();
		}
		executor.execute(() -> runLogin(login));
	}

	/**
	 * Stops the interactive login in progress, if any: it stops waiting for the browser and its result is never
	 * used, so an approval that comes later changes nothing. The screen goes back to what it showed before. The
	 * silent start-up login is left alone.
	 */
	public void cancelLogin() {
		synchronized (loginLock) {
			if (runningLogin == NONE) {
				return;
			}
			runningLogin = NONE;
			state = beforeLogin;
			if (loginThread != null) {
				loginThread.interrupt();
			}
		}
		LOGGER.info("Microsoft login cancelled");
	}

	private void runLogin(long login) {
		synchronized (loginLock) {
			if (runningLogin != login) {
				return;
			}
			loginThread = Thread.currentThread();
		}
		boolean accepted = false;
		try {
			MinecraftSession session = flow.login();
			accepted = accept(login);
			if (accepted) {
				switchTo(session);
			}
		} catch (AuthException e) {
			if (accept(login)) {
				LOGGER.warn("Microsoft login failed: {}", e.getMessage());
				state = new State.Failed(e.getMessage());
			}
		} catch (RuntimeException | StackOverflowError e) {
			// Also when the game refused the accepted session: the screen must not stay on "connecting".
			if (accepted || accept(login)) {
				LOGGER.error("Microsoft login failed", e);
				state = new State.Failed(UNEXPECTED_ERROR);
			}
		} finally {
			synchronized (loginLock) {
				if (loginThread == Thread.currentThread()) {
					loginThread = null;
				}
			}
			// A cancel may have interrupted this thread; the executor's next task must not start interrupted.
			Thread.interrupted();
		}
	}

	/** Takes the login's result unless it was cancelled; from here on cancelling it does nothing. */
	private boolean accept(long login) {
		synchronized (loginLock) {
			if (runningLogin != login) {
				return false;
			}
			runningLogin = NONE;
			loginThread = null;
			return true;
		}
	}

	/** The flow asks the player to approve a code; a cancelled login's code is not shown. */
	private void showCode(DeviceCode code) {
		synchronized (loginLock) {
			if (runningLogin != NONE) {
				state = new State.Waiting(code);
			}
		}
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
