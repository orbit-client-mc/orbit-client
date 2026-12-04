package me.hazch.pvpclient.visual.shaderpack.source;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PackDiscoveryFindTest {

	@TempDir
	Path folder;

	private void pack(String name) throws IOException {
		Files.createDirectories(folder.resolve(name).resolve("shaders"));
		Files.writeString(folder.resolve(name).resolve("shaders/final.fsh"), "void main() {}", StandardCharsets.UTF_8);
	}

	@Test
	void findsAFolderPackIgnoringCase() throws IOException {
		pack("Beta");
		assertThat(PackDiscovery.find(folder, "beta")).map(PackDiscovery.Entry::name).contains("Beta");
	}

	@Test
	void aNameWithoutDotZipFindsTheZip() throws IOException {
		Files.write(folder.resolve("Mellow.zip"), new byte[0]);
		assertThat(PackDiscovery.find(folder, "mellow")).map(PackDiscovery.Entry::name).contains("Mellow.zip");
	}

	@Test
	void anUnknownNameFindsNothing() throws IOException {
		pack("Beta");
		assertThat(PackDiscovery.find(folder, "Gamma")).isEmpty();
	}
}
