package me.hazch.pvpclient.font;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import me.hazch.pvpclient.font.download.RemoteFont;
import org.junit.jupiter.api.Test;

class FontFaceTest {

	private static final List<RemoteFont> DOWNLOADED = Arrays.stream(FontFace.values())
		.map(FontFace::remote).filter(Objects::nonNull).toList();

	@Test
	void everyDownloadedFontIsPinnedToOneVersionAndFile() {
		assertThat(DOWNLOADED).hasSize(8).allSatisfy(font -> {
			assertThat(font.version()).matches("\\d+\\.\\d+\\.\\d+");
			assertThat(font.sha256()).matches("[0-9a-f]{64}");
			assertThat(font.address().getScheme()).isEqualTo("https");
			assertThat(font.address().getHost()).isEqualTo("cdn.jsdelivr.net");
			assertThat(font.address().getPath()).contains(font.id() + "@" + font.version() + "/");
		});
		assertThat(DOWNLOADED.stream().map(RemoteFont::fileName).distinct()).hasSize(DOWNLOADED.size());
	}

	@Test
	void aFaceComesFromOnePlaceAtMost() {
		for (FontFace face : FontFace.values()) {
			assertThat(face.bundled() == null || face.remote() == null).as(face.name()).isTrue();
		}
		assertThat(FontFace.FILE.remote()).isNull();
	}
}
