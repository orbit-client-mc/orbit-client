package me.hazch.pvpclient.auth.msa;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

import me.hazch.pvpclient.auth.account.AccountManager;
import me.hazch.pvpclient.auth.store.RefreshTokenStore;

/**
 * Logs in a Microsoft account and returns its Minecraft session.
 *
 * <ul>
 *   <li>{@link #resume()} only uses the stored refresh token: silent, for start-up.</li>
 *   <li>{@link #login()} tries the stored token and otherwise asks the player to approve a device code.</li>
 * </ul>
 * The new refresh token is stored after every successful Microsoft step, because Microsoft rotates it.
 */
public final class MicrosoftLogin implements AccountManager.LoginFlow {

	/** Waits between device-code polls; replaced in tests. */
	public interface Sleeper {
		void sleep(long millis) throws InterruptedException;
	}

	private static final long MILLIS_PER_SECOND = 1000L;
	/** Microsoft asks to add 5 s to the interval on every {@code slow_down}. */
	private static final int SLOW_DOWN_SECONDS = 5;

	private final MsaClient client;
	private final RefreshTokenStore store;
	private final Consumer<DeviceCode> prompt;
	private final Sleeper sleeper;

	public MicrosoftLogin(MsaClient client, RefreshTokenStore store, Consumer<DeviceCode> prompt, Sleeper sleeper) {
		this.client = Objects.requireNonNull(client, "client");
		this.store = Objects.requireNonNull(store, "store");
		this.prompt = Objects.requireNonNull(prompt, "prompt");
		this.sleeper = Objects.requireNonNull(sleeper, "sleeper");
	}

	/** @return empty when there is no stored login or it is no longer valid */
	public Optional<MinecraftSession> resume() throws AuthException {
		Optional<MsaClient.MicrosoftTokens> tokens = refreshStored();
		return tokens.isPresent() ? Optional.of(minecraftSession(tokens.get())) : Optional.empty();
	}

	public MinecraftSession login() throws AuthException {
		Optional<MsaClient.MicrosoftTokens> tokens = refreshStored();
		return minecraftSession(tokens.isPresent() ? tokens.get() : deviceCodeLogin());
	}

	/** Forgets the stored login; the next {@link #login()} asks for a device code again. */
	public void forget() throws AuthException {
		store.clear();
	}

	private Optional<MsaClient.MicrosoftTokens> refreshStored() throws AuthException {
		Optional<String> stored = store.read();
		return stored.isPresent() ? client.refresh(stored.get()) : Optional.empty();
	}

	private MinecraftSession minecraftSession(MsaClient.MicrosoftTokens tokens) throws AuthException {
		store.write(tokens.refreshToken());
		MsaClient.XboxToken xsts = client.xsts(client.xboxLive(tokens.accessToken()));
		return client.profile(client.minecraftToken(xsts));
	}

	private MsaClient.MicrosoftTokens deviceCodeLogin() throws AuthException {
		DeviceCode code = client.startDeviceCode();
		prompt.accept(code);
		long intervalMillis = code.intervalSeconds() * MILLIS_PER_SECOND;
		long maxPolls = Math.max(1, code.expiresInSeconds() / Math.max(1, code.intervalSeconds()));
		for (long polls = 0; polls <= maxPolls; polls++) {
			MsaClient.Poll poll = client.pollDeviceCode(code);
			if (poll instanceof MsaClient.Poll.Done done) {
				return done.tokens();
			}
			if (poll instanceof MsaClient.Poll.SlowDown) {
				intervalMillis += SLOW_DOWN_SECONDS * MILLIS_PER_SECOND;
			}
			try {
				sleeper.sleep(intervalMillis);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new AuthException("Login cancelled", e);
			}
		}
		throw new AuthException("The login code expired; try again");
	}
}
