package me.hazch.pvpclient.auth.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import me.hazch.pvpclient.auth.msa.AuthException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RefreshTokenStoreTest {

	private static final int DEEP = 100_000;

	@TempDir
	Path dir;

	@Test
	void readsWhatItWrote() throws AuthException {
		RefreshTokenStore store = new RefreshTokenStore(dir.resolve("account.json"));

		store.write("refresh");

		assertThat(store.read()).hasValue("refresh");
	}

	@Test
	void ignoresAFileTooBigToBeItsOwn() throws IOException {
		Path file = dir.resolve("account.json");
		Files.writeString(file, "{\"refreshToken\":\"" + "x".repeat((int) RefreshTokenStore.MAX_FILE_BYTES) + "\"}");

		assertThat(new RefreshTokenStore(file).read()).isEmpty();
	}

	@Test
	void ignoresAFileNestedDeepEnoughToOverflowTheStack() throws IOException {
		Path file = dir.resolve("account.json");
		Files.writeString(file, "[".repeat(DEEP) + "]".repeat(DEEP));

		assertThat(new RefreshTokenStore(file).read()).isEmpty();
	}
}
