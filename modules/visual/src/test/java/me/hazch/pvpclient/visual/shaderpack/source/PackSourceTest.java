package me.hazch.pvpclient.visual.shaderpack.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PackSourceTest {

	@TempDir
	Path temp;

	private Path folderPack() throws IOException {
		Path pack = Files.createDirectories(temp.resolve("MyPack"));
		Files.createDirectories(pack.resolve("shaders/lib"));
		Files.writeString(pack.resolve("shaders/final.fsh"), "void main() {}", StandardCharsets.UTF_8);
		Files.writeString(pack.resolve("shaders/composite.fsh"), "// composite", StandardCharsets.UTF_8);
		Files.writeString(pack.resolve("shaders/lib/a.glsl"), "float a;", StandardCharsets.UTF_8);
		Files.writeString(temp.resolve("secret.txt"), "private", StandardCharsets.UTF_8);
		return pack;
	}

	private Path zipPack(String... entries) throws IOException {
		Path zip = temp.resolve("MyPack.zip");
		try (OutputStream out = Files.newOutputStream(zip); ZipOutputStream zos = new ZipOutputStream(out)) {
			for (int i = 0; i < entries.length; i += 2) {
				zos.putNextEntry(new ZipEntry(entries[i]));
				zos.write(entries[i + 1].getBytes(StandardCharsets.UTF_8));
				zos.closeEntry();
			}
		}
		return zip;
	}

	@Test
	void folderReadsATextFile() throws IOException {
		try (PackSource source = new DirectoryPackSource(folderPack())) {
			assertThat(source.readText("shaders/final.fsh")).contains("void main() {}");
			assertThat(source.name()).isEqualTo("MyPack");
		}
	}

	@Test
	void folderReportsMissingFilesAsEmpty() throws IOException {
		try (PackSource source = new DirectoryPackSource(folderPack())) {
			assertThat(source.readText("shaders/missing.fsh")).isEmpty();
			assertThat(source.exists("shaders/missing.fsh")).isFalse();
			assertThat(source.exists("shaders/final.fsh")).isTrue();
		}
	}

	@Test
	void folderRefusesToLeaveThePack() throws IOException {
		try (PackSource source = new DirectoryPackSource(folderPack())) {
			assertThat(source.readText("../secret.txt")).isEmpty();
			assertThat(source.readText("shaders/../../secret.txt")).isEmpty();
		}
	}

	@Test
	void folderListsFilesDirectlyInsideADirectory() throws IOException {
		try (PackSource source = new DirectoryPackSource(folderPack())) {
			assertThat(source.list("shaders")).containsExactly("composite.fsh", "final.fsh");
			assertThat(source.list("shaders/lib")).containsExactly("a.glsl");
			assertThat(source.list("nothing")).isEmpty();
		}
	}

	@Test
	void folderRefusesFilesAboveTheSizeLimit() throws IOException {
		try (PackSource source = new DirectoryPackSource(folderPack(), 8)) {
			assertThatThrownBy(() -> source.readText("shaders/final.fsh"))
				.isInstanceOf(PackException.class)
				.hasMessageContaining("shaders/final.fsh");
		}
	}

	@Test
	void folderTreatsAPathWindowsCannotHoldAsMissingInsteadOfFailing() throws IOException {
		try (PackSource source = new DirectoryPackSource(folderPack())) {
			assertThat(source.exists("shaders/x?.glsl")).isFalse();
			assertThat(source.readText("shaders/a<b.fsh")).isEmpty();
			assertThat(source.readText("shaders/final.fsh ")).isEmpty();
			assertThat(source.list("shaders/a|b")).isEmpty();
		}
	}

	@Test
	void textIsReadLeniently() throws IOException {
		Path pack = folderPack();
		byte[] withBomAndBadByte = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, '#', 'a', (byte) 0xFF, 'b'};
		Files.write(pack.resolve("shaders/odd.fsh"), withBomAndBadByte);
		try (PackSource source = new DirectoryPackSource(pack)) {
			assertThat(source.readText("shaders/odd.fsh")).contains("#a�b");
		}
	}

	@Test
	void aByteOrderMarkIsNotPartOfTheText() {
		assertThat(PackSource.decode("﻿hello".getBytes(StandardCharsets.UTF_8))).isEqualTo("hello");
		assertThat(PackSource.decode("hello".getBytes(StandardCharsets.UTF_8))).isEqualTo("hello");
	}

	@Test
	void textFilesAreLimitedMoreTightlyThanOtherFiles() throws IOException {
		Path pack = folderPack();
		Files.write(pack.resolve("shaders/huge.fsh"), new byte[(int) PackSource.MAX_TEXT_BYTES + 1]);
		try (PackSource source = new DirectoryPackSource(pack)) {
			assertThatThrownBy(() -> source.readText("shaders/huge.fsh")).isInstanceOf(PackException.class);
			assertThat(source.readBytes("shaders/huge.fsh")).isPresent();
		}
	}

	@Test
	void aPackExceptionNeverCarriesControlCharactersOrColourCodesOrAnEssay() {
		PackException e = new PackException("bad §c name\n\r‮" + "x".repeat(500));
		assertThat(e.getMessage()).doesNotContain("§").doesNotContain("\n").doesNotContain("\r").doesNotContain("‮");
		assertThat(e.getMessage().length()).isLessThanOrEqualTo(203);
		assertThat(e.getMessage()).endsWith("...");
	}

	@Test
	void zipFindsAPackInsideASingleWrapperFolder() throws IOException {
		Path zip = zipPack("Pack-main/shaders/final.fsh", "a", "Pack-main/shaders/lib/a.glsl", "b", "Pack-main/README.md", "r");
		try (PackSource source = new ZipPackSource(zip)) {
			assertThat(source.exists("shaders/final.fsh")).isTrue();
			assertThat(source.list("shaders")).containsExactly("final.fsh");
			assertThat(source.readText("shaders/lib/a.glsl")).contains("b");
		}
	}

	@Test
	void zipKeepsItsLayoutWhenTheShadersFolderIsAtTheRoot() throws IOException {
		Path zip = zipPack("shaders/final.fsh", "a", "docs/readme.txt", "r");
		try (PackSource source = new ZipPackSource(zip)) {
			assertThat(source.exists("shaders/final.fsh")).isTrue();
			assertThat(source.exists("docs/readme.txt")).isTrue();
		}
	}

	@Test
	void zipWithSeveralTopLevelFoldersIsNotUnwrapped() throws IOException {
		Path zip = zipPack("one/shaders/final.fsh", "a", "two/shaders/final.fsh", "b");
		try (PackSource source = new ZipPackSource(zip)) {
			assertThat(source.exists("shaders/final.fsh")).isFalse();
			assertThat(source.exists("one/shaders/final.fsh")).isTrue();
		}
	}

	private Path zipOfEmptyEntries(String name, int count, java.util.function.IntFunction<String> entryName) throws IOException {
		Path zip = temp.resolve(name);
		try (OutputStream out = Files.newOutputStream(zip); ZipOutputStream zos = new ZipOutputStream(out)) {
			for (int i = 0; i < count; i++) {
				zos.putNextEntry(new ZipEntry(entryName.apply(i)));
				zos.closeEntry();
			}
		}
		return zip;
	}

	@Test
	void zipWithTooManyFilesIsRefusedAndItsHandleIsReleased() throws IOException {
		Path zip = zipOfEmptyEntries("many.zip", 51, i -> "shaders/f" + i + ".glsl");
		assertThatThrownBy(() -> new ZipPackSource(zip, PackSource.MAX_ENTRY_BYTES, 50))
			.isInstanceOf(PackException.class).hasMessageContaining("too many");
		// On Windows a zip that is still open cannot be deleted, so this proves the handle was closed.
		Files.delete(zip);
		assertThat(zip).doesNotExist();
	}

	@Test
	void entriesThatAreRefusedOrAreFoldersStillCountTowardsTheLimit() throws IOException {
		Path refused = zipOfEmptyEntries("refused.zip", 51, i -> "../up" + i + ".txt");
		Path folders = zipOfEmptyEntries("folders.zip", 51, i -> "shaders/dir" + i + "/");
		Path unsafeNames = zipOfEmptyEntries("unsafe.zip", 51, i -> "shaders/x" + i + "?.glsl");
		for (Path zip : new Path[] {refused, folders, unsafeNames}) {
			assertThatThrownBy(() -> new ZipPackSource(zip, PackSource.MAX_ENTRY_BYTES, 50))
				.as(zip.getFileName().toString()).isInstanceOf(PackException.class).hasMessageContaining("too many");
		}
	}

	@Test
	void theDefaultEntryLimitLetsARealPackThrough() throws IOException {
		Path zip = zipOfEmptyEntries("real.zip", 200, i -> "shaders/f" + i + ".glsl");
		try (PackSource source = new ZipPackSource(zip)) {
			assertThat(source.list("shaders")).hasSize(200);
		}
	}

	@Test
	void zipReadsATextFile() throws IOException {
		try (PackSource source = new ZipPackSource(zipPack("shaders/final.fsh", "void main() {}"))) {
			assertThat(source.readText("shaders/final.fsh")).contains("void main() {}");
			assertThat(source.name()).isEqualTo("MyPack.zip");
		}
	}

	@Test
	void zipListsFilesDirectlyInsideADirectory() throws IOException {
		Path zip = zipPack("shaders/final.fsh", "a", "shaders/lib/a.glsl", "b", "shaders/composite.fsh", "c");
		try (PackSource source = new ZipPackSource(zip)) {
			assertThat(source.list("shaders")).containsExactly("composite.fsh", "final.fsh");
			assertThat(source.list("shaders/lib")).containsExactly("a.glsl");
		}
	}

	@Test
	void zipEntriesThatClimbOutOfThePackAreIgnored() throws IOException {
		Path zip = zipPack("../evil.txt", "x", "shaders/final.fsh", "ok");
		try (PackSource source = new ZipPackSource(zip)) {
			assertThat(source.readText("../evil.txt")).isEmpty();
			assertThat(source.readText("evil.txt")).isEmpty();
			assertThat(source.list("")).containsExactly();
			assertThat(source.exists("shaders/final.fsh")).isTrue();
		}
	}

	@Test
	void zipRefusesEntriesAboveTheSizeLimit() throws IOException {
		try (PackSource source = new ZipPackSource(zipPack("shaders/big.fsh", "0123456789"), 4)) {
			assertThatThrownBy(() -> source.readText("shaders/big.fsh"))
				.isInstanceOf(PackException.class)
				.hasMessageContaining("shaders/big.fsh");
		}
	}
}
