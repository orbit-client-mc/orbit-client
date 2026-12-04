package me.hazch.pvpclient.apollo;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.apache.logging.log4j.LogManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ApolloServersTest {

	@TempDir
	Path dir;

	private Path file() {
		return dir.resolve("pvpclient-apollo.json");
	}

	private ApolloServers load() {
		return ApolloServers.load(file(), LogManager.getLogger("test"));
	}

	@Test
	void noServerIsEnabledUntilThePlayerAddsIt() {
		assertThat(load().contains("mp:play.example.net")).isFalse();
	}

	@Test
	void addingAndRemovingIsSaved() {
		assertThat(load().set("mp:play.example.net", true)).isTrue();
		assertThat(load().contains("mp:play.example.net")).isTrue();

		load().set("mp:play.example.net", false);

		assertThat(load().contains("mp:play.example.net")).isFalse();
	}

	@Test
	void onlyServersCanBeListed() {
		assertThat(load().set("sp:New World", true)).isFalse();
		assertThat(load().contains("sp:New World")).isFalse();
	}

	@Test
	void theListIsCapped() {
		ApolloServers servers = load();
		for (int i = 0; i < ApolloServers.MAX; i++) {
			assertThat(servers.set("mp:" + i, true)).isTrue();
		}

		assertThat(servers.set("mp:extra", true)).isFalse();
		assertThat(servers.contains("mp:extra")).isFalse();
		assertThat(servers.set("mp:0", false)).isTrue();
	}

	@Test
	void aNewerFileEnablesNothingAndIsLeftUntouched() throws IOException {
		String newer = "{\"schema\":2,\"servers\":[\"mp:a\"]}";
		Files.writeString(file(), newer);
		ApolloServers servers = load();

		assertThat(servers.contains("mp:a")).isFalse();
		assertThat(servers.set("mp:b", true)).isFalse();
		assertThat(Files.readString(file())).isEqualTo(newer);
	}

	/** Loads a list with one server from a folder that then turns into a file, so saving fails. */
	private ApolloServers unsavable() throws IOException {
		Path folder = dir.resolve("config");
		Path file = folder.resolve("pvpclient-apollo.json");
		Files.createDirectories(folder);
		Files.writeString(file, "{\"schema\":1,\"servers\":[\"mp:a\"]}");
		ApolloServers servers = ApolloServers.load(file, LogManager.getLogger("test"));
		Files.delete(file);
		Files.delete(folder);
		Files.writeString(folder, "in the way");
		return servers;
	}

	@Test
	void aServerIsNotEnabledWhenTheListCannotBeSaved() throws IOException {
		ApolloServers servers = unsavable();

		assertThat(servers.set("mp:b", true)).isFalse();
		assertThat(servers.contains("mp:b")).isFalse();
		assertThat(servers.contains("mp:a")).isTrue();
	}

	@Test
	void aServerIsDisabledEvenWhenThatCannotBeSaved() throws IOException {
		ApolloServers servers = unsavable();

		assertThat(servers.set("mp:a", false)).isFalse();
		assertThat(servers.contains("mp:a")).isFalse();
	}

	@Test
	void anOversizedFileIsNotReadAndStaysUntouched() throws IOException {
		String huge = "{\"schema\":1,\"servers\":[\"mp:a\"]}" + " ".repeat((int) ApolloServers.MAX_FILE_BYTES);
		Files.writeString(file(), huge);
		ApolloServers servers = load();

		assertThat(servers.contains("mp:a")).isFalse();
		assertThat(servers.set("mp:b", true)).isFalse();
		assertThat(Files.size(file())).isEqualTo(huge.length());
	}

	@Test
	void entriesThatAreNotServerNamesAreSkipped() throws IOException {
		Files.writeString(file(), "{\"schema\":1,\"servers\":[7,\"sp:x\",null,\"mp:ok\",{}]}");

		assertThat(load().contains("mp:ok")).isTrue();
		assertThat(load().contains("sp:x")).isFalse();
	}
}
