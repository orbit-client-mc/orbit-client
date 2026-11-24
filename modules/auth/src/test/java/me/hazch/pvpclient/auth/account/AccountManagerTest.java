package me.hazch.pvpclient.auth.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import me.hazch.pvpclient.auth.msa.AuthException;
import me.hazch.pvpclient.auth.msa.DeviceCode;
import me.hazch.pvpclient.auth.msa.MinecraftSession;
import org.junit.jupiter.api.Test;

class AccountManagerTest {

	private static final MinecraftSession SESSION = new MinecraftSession("hazch", "069a79f444e94726a5befca90e38aaf5", "mc");
	private static final DeviceCode CODE = new DeviceCode("dev", "ABCD-EFGH", URI.create("https://microsoft.com/link"), 900, 5);

	private final List<MinecraftSession> applied = new ArrayList<>();
	private final List<Boolean> restoredOffline = new ArrayList<>();
	private final List<AccountManager.State> seenWhileLoggingIn = new ArrayList<>();

	private final class FakeFlow implements AccountManager.LoginFlow {
		private final Consumer<DeviceCode> prompt;
		Optional<MinecraftSession> resumeResult = Optional.empty();
		AuthException failure;
		boolean forgotten;

		FakeFlow(Consumer<DeviceCode> prompt) {
			this.prompt = prompt;
		}

		@Override
		public Optional<MinecraftSession> resume() throws AuthException {
			if (failure != null) {
				throw failure;
			}
			return resumeResult;
		}

		@Override
		public MinecraftSession login() throws AuthException {
			prompt.accept(CODE);
			seenWhileLoggingIn.add(manager.state());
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
	void withoutAClientIdNothingRuns() {
		AccountManager unconfigured = AccountManager.unconfigured();

		unconfigured.login();

		assertThat(unconfigured.state()).isEqualTo(new AccountManager.State.NotConfigured());
	}
}
