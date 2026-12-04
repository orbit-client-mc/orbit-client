package me.hazch.pvpclient.visual.shaderpack.source;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PackDiscoveryTest {

	@TempDir
	Path folder;

	private void unpackedPack(String name) throws IOException {
		Files.createDirectories(folder.resolve(name).resolve("shaders"));
		Files.writeString(folder.resolve(name).resolve("shaders/final.fsh"), "void main() {}", StandardCharsets.UTF_8);
	}

	private void zippedPack(String fileName) throws IOException {
		try (OutputStream out = Files.newOutputStream(folder.resolve(fileName)); ZipOutputStream zip = new ZipOutputStream(out)) {
			zip.putNextEntry(new ZipEntry("shaders/final.fsh"));
			zip.write("void main() {}".getBytes(StandardCharsets.UTF_8));
			zip.closeEntry();
		}
	}

	@Test
	void aMissingFolderHasNoPacks() throws IOException {
		assertThat(PackDiscovery.list(folder.resolve("nope"))).isEmpty();
	}

	@Test
	void listsFolderPacksAndZipPacksSortedIgnoringCase() throws IOException {
		unpackedPack("beta");
		zippedPack("Alpha.zip");
		unpackedPack("Gamma");
		assertThat(PackDiscovery.list(folder)).extracting(PackDiscovery.Entry::name)
			.containsExactly("Alpha.zip", "beta", "Gamma");
	}

	@Test
	void ignoresFoldersWithoutAShadersFolderAndOtherFiles() throws IOException {
		Files.createDirectories(folder.resolve("random"));
		Files.writeString(folder.resolve("notes.txt"), "hi", StandardCharsets.UTF_8);
		Files.writeString(folder.resolve("beta.txt"), "options", StandardCharsets.UTF_8);
		unpackedPack("beta");
		assertThat(PackDiscovery.list(folder)).extracting(PackDiscovery.Entry::name).containsExactly("beta");
	}

	@Test
	void anEntryOpensAsAPackSource() throws IOException {
		unpackedPack("beta");
		zippedPack("Alpha.zip");
		for (PackDiscovery.Entry entry : PackDiscovery.list(folder)) {
			try (PackSource source = PackDiscovery.open(entry)) {
				assertThat(source.readText("shaders/final.fsh")).contains("void main() {}");
			}
		}
	}
}
