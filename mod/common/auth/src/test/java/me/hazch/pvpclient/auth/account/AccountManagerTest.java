package me.hazch.pvpclient.auth.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import me.hazch.pvpclient.auth.msa.AuthException;
import me.hazch.pvpclient.auth.msa.DeviceCode;
import me.hazch.pvpclient.auth.msa.MinecraftSession;
import org.junit.jupiter.api.Test;

class AccountManagerTest {

	private static final MinecraftSession SESSION = new MinecraftSession("hazch", "069a79f444e94726a5befca90e38aaf5", "mc");
	private static final long WAIT_SECONDS = 5;
	private static final DeviceCode CODE = new DeviceCode("dev", "ABCD-EFGH", URI.create("https://microsoft.com/link"), 900, 5);

	private final List<MinecraftSession> applied = new ArrayList<>();
	private final List<Boolean> restoredOffline = new ArrayList<>();
	private final List<AccountManager.State> seenWhileLoggingIn = new ArrayList<>();

	private final class FakeFlow implements AccountManager.LoginFlow {
		private final Consumer<DeviceCode> prompt;
		Optional<MinecraftSession> resumeResult = Optional.empty();
		AuthException failure;
		RuntimeException crash;
		Error error;
		/** Runs inside login, before its device code is shown. */
		Runnable beforeCode = () -> { };
		boolean forgotten;

		FakeFlow(Consumer<DeviceCode> prompt) {
			this.prompt = prompt;
		}

		@Override
		public Optional<MinecraftSession> resume() throws AuthException {
			if (error != null) {
				throw error;
			}
			if (failure != null) {
				throw failure;
			}
			return resumeResult;
		}

		@Override
		public MinecraftSession login() throws AuthException {
			beforeCode.run();
			prompt.accept(CODE);
			seenWhileLoggingIn.add(manager.state());
			if (crash != null) {
				throw crash;
			}
			if (error != null) {
				throw error;
			}
			if (failure != null) {
				throw failure;
			}
			return SESSION;
		}

		@Override
		public void forget() {
			forgotten = true;
		}
	}

	private FakeFlow flow;
	private AccountManager manager;

	private AccountManager create() {
		manager = new AccountManager(prompt -> flow = new FakeFlow(prompt), Runnable::run, new AccountManager.SessionTarget() {
			@Override
			public void apply(MinecraftSession session) {
				applied.add(session);
			}

			@Override
			public void restoreOffline() {
				restoredOffline.add(true);
			}
		});
		return manager;
	}

	@Test
	void interactiveLoginShowsTheCodeThenSwitchesTheSession() {
		create().login();

		assertThat(seenWhileLoggingIn).singleElement().isEqualTo(new AccountManager.State.Waiting(CODE));
		assertThat(manager.state()).isEqualTo(new AccountManager.State.LoggedIn("hazch"));
		assertThat(applied).containsExactly(SESSION);
	}

	@Test
	void failedLoginKeepsTheCurrentSessionAndShowsWhy() {
		create();
		flow.failure = new AuthException("This Microsoft account does not own Minecraft: Java Edition");

		manager.login();

		assertThat(manager.state()).isEqualTo(new AccountManager.State.Failed("This Microsoft account does not own Minecraft: Java Edition"));
		assertThat(applied).isEmpty();
	}

	@Test
	void resumeSwitchesSilentlyWhenALoginIsStored() {
		create();
		flow.resumeResult = Optional.of(SESSION);

		manager.resume();

		assertThat(manager.state()).isEqualTo(new AccountManager.State.LoggedIn("hazch"));
		assertThat(applied).containsExactly(SESSION);
	}

	@Test
	void resumeWithoutAStoredLoginStaysOffline() {
		create().resume();

		assertThat(manager.state()).isEqualTo(new AccountManager.State.Offline());
		assertThat(applied).isEmpty();
	}

	@Test
	void logoutForgetsTheLoginAndRestoresTheOfflineSession() {
		create().login();

		manager.logout();

		assertThat(flow.forgotten).isTrue();
		assertThat(restoredOffline).containsExactly(true);
		assertThat(manager.state()).isEqualTo(new AccountManager.State.Offline());
	}

	@Test
	void unexpectedErrorEndsTheLoginInsteadOfLeavingItConnecting() {
		create();
		flow.crash = new IllegalStateException("boom");

		manager.login();

		assertThat(manager.state()).isInstanceOf(AccountManager.State.Failed.class);
		assertThat(manager.isBusy()).isFalse();
		assertThat(applied).isEmpty();
	}

	@Test
	void aCancelledLoginNeverSwitchesTheSessionEvenIfApprovedLater() {
		create();
		flow.beforeCode = manager::cancelLogin;

		manager.login();

		assertThat(applied).isEmpty();
		assertThat(seenWhileLoggingIn).singleElement().isEqualTo(new AccountManager.State.Offline());
		assertThat(manager.state()).isEqualTo(new AccountManager.State.Offline());
		assertThat(manager.isBusy()).isFalse();
	}

	@Test
	void aCancelledLoginThatThenFailsShowsNoError() {
		create();
		flow.failure = new AuthException("Login cancelled");
		flow.beforeCode = manager::cancelLogin;

		manager.login();

		assertThat(manager.state()).isEqualTo(new AccountManager.State.Offline());
	}

	@Test
	void cancellingWithNoLoginRunningKeepsTheAccount() {
		create().login();

		manager.cancelLogin();

		assertThat(manager.state()).isEqualTo(new AccountManager.State.LoggedIn("hazch"));
		assertThat(applied).containsExactly(SESSION);
	}

	@Test
	void cancellingStopsALoginThatWaitsForTheBrowser() throws InterruptedException {
		CountDownLatch waiting = new CountDownLatch(1);
		AtomicBoolean interrupted = new AtomicBoolean();
		AccountManager waitingManager = new AccountManager(prompt -> new BlockingFlow(prompt, waiting, interrupted),
			task -> new Thread(task, "login-test").start(), new AccountManager.SessionTarget() {
				@Override
				public void apply(MinecraftSession session) {
					applied.add(session);
				}

				@Override
				public void restoreOffline() {
				}
			});
		waitingManager.login();
		assertThat(waiting.await(WAIT_SECONDS, TimeUnit.SECONDS)).isTrue();

		waitingManager.cancelLogin();

		assertThat(waitingManager.state()).isEqualTo(new AccountManager.State.Offline());
		assertThat(BlockingFlow.awaitEnd()).isTrue();
		assertThat(interrupted).isTrue();
		assertThat(applied).isEmpty();
	}

	@Test
	void aStackOverflowEndsTheLoginInsteadOfLeavingItConnecting() {
		create();
		flow.error = new StackOverflowError();

		manager.login();

		assertThat(manager.state()).isInstanceOf(AccountManager.State.Failed.class);
		assertThat(manager.isBusy()).isFalse();
	}

	@Test
	void aStackOverflowWhileResumingStaysOffline() {
		create();
		flow.error = new StackOverflowError();

		manager.resume();

		assertThat(manager.state()).isEqualTo(new AccountManager.State.Offline());
	}

	@Test
	void aSessionTheGameRefusesEndsTheLoginInsteadOfLeavingItConnecting() {
		AccountManager refusing = new AccountManager(prompt -> new FakeFlow(prompt), Runnable::run,
			new AccountManager.SessionTarget() {
				@Override
				public void apply(MinecraftSession session) {
					throw new IllegalStateException("refused");
				}

				@Override
				public void restoreOffline() {
				}
			});
		manager = refusing;

		refusing.login();

		assertThat(refusing.state()).isInstanceOf(AccountManager.State.Failed.class);
		assertThat(refusing.isBusy()).isFalse();
	}

	@Test
	void withoutAClientIdNothingRuns() {
		AccountManager unconfigured = AccountManager.unconfigured();

		unconfigured.login();

		assertThat(unconfigured.state()).isEqualTo(new AccountManager.State.NotConfigured());
	}

	/** Shows its code, then waits for the browser the way {@code MicrosoftLogin} does: asleep between polls. */
	private static final class BlockingFlow implements AccountManager.LoginFlow {
		private static final CountDownLatch ENDED = new CountDownLatch(1);
		private final Consumer<DeviceCode> prompt;
		private final CountDownLatch waiting;
		private final AtomicBoolean interrupted;

		BlockingFlow(Consumer<DeviceCode> prompt, CountDownLatch waiting, AtomicBoolean interrupted) {
			this.prompt = prompt;
			this.waiting = waiting;
			this.interrupted = interrupted;
		}

		static boolean awaitEnd() throws InterruptedException {
			return ENDED.await(WAIT_SECONDS, TimeUnit.SECONDS);
		}

		@Override
		public Optional<MinecraftSession> resume() {
			return Optional.empty();
		}

		@Override
		public MinecraftSession login() throws AuthException {
			prompt.accept(CODE);
			waiting.countDown();
			try {
				Thread.sleep(TimeUnit.SECONDS.toMillis(WAIT_SECONDS * 2));
				return SESSION;
			} catch (InterruptedException e) {
				interrupted.set(true);
				Thread.currentThread().interrupt();
				throw new AuthException("Login cancelled", e);
			} finally {
				ENDED.countDown();
			}
		}

		@Override
		public void forget() {
		}
	}
}
