package me.hazch.pvpclient.cosmetics.cape;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import me.hazch.pvpclient.cosmetics.cape.TestImages.Frame;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Small files made to use up the memory or the time of whoever reads them. */
class CapeImageReaderLimitsTest {

	/** Generous: these take well under a second to read, and took from ten seconds to minutes before. */
	private static final Duration SOON = Duration.ofSeconds(8);

	@TempDir
	Path dir;

	/**
	 * Java reads a PNG with a palette another way, so each kind of picture is tried with each kind of text. The types are
	 * BufferedImage's: 1 is true colour, 6 true colour with transparency, 10 grey, 13 a palette.
	 */
	@ParameterizedTest
	@CsvSource({"zTXt, 1", "iTXt, 1", "zTXt, 13", "iTXt, 13", "zTXt, 10", "iTXt, 6"})
	void theTextInsideAPngIsNeverUnpacked(String chunk, int imageType) throws Exception {
		Path file = HostileImages.pngWithBrokenCompressedText(dir.resolve("a.png"), chunk, imageType);

		// The file does its job: whoever reads its extras fails.
		assertThatThrownBy(() -> readWithItsExtras(file)).isInstanceOf(IOException.class);
		assertThat(CapeImageReader.read(file).frames()).hasSize(1);
		assertThat(CapeImageReader.preview(file).sourceWidth()).isEqualTo(10);
	}

	/** As ImageIO reads a file unless told to leave the extras out. */
	private static void readWithItsExtras(Path file) throws IOException {
		try (ImageInputStream in = ImageIO.createImageInputStream(file.toFile())) {
			ImageReader reader = ImageIO.getImageReaders(in).next();
			try {
				reader.setInput(in, false, false);
				reader.read(0);
				reader.getImageMetadata(0);
			} finally {
				reader.dispose();
			}
		}
	}

	/** A line of pixels is cheap to claim, and its rows alone can take more memory than a whole large picture. */
	@ParameterizedTest
	@CsvSource({"64000000, 1", "1, 64000000", "16385, 4", "4, 16385"})
	void aStillWithOneEnormousSideIsRefused(int width, int height) throws IOException {
		Path file = TestImages.pngClaiming(dir.resolve("line.png"), width, height);

		assertThatThrownBy(() -> CapeImageReader.read(file)).hasMessageContaining("grande");
		assertThatThrownBy(() -> CapeImageReader.preview(file)).hasMessageContaining("grande");
	}

	@Test
	void aGifStuffedWithEmptyCommentsIsReadSoon() throws Exception {
		Path file = HostileImages.gifWithEmptyComments(shortGif(), 700_000);

		assertTimeoutPreemptively(SOON, () -> {
			assertThat(CapeImageReader.read(file).frames()).hasSize(2);
			assertThat(CapeImageReader.preview(file).sourceWidth()).isEqualTo(10);
		});
	}

	@Test
	void aGifWithOneEndlessCommentIsReadSoon() throws Exception {
		Path file = HostileImages.gifWithLongComment(shortGif(), 12_000);

		assertTimeoutPreemptively(SOON, () -> assertThat(CapeImageReader.read(file).frames()).hasSize(2));
	}

	@Test
	void theScreenOfAGifMayBeLargerThanItsFirstFrame() throws Exception {
		Path file = HostileImages.gifOnAScreenOf(shortGif(), 40, 64);

		CapePreview preview = CapeImageReader.preview(file);

		assertThat(preview.sourceWidth()).isEqualTo(40);
		assertThat(preview.sourceHeight()).isEqualTo(64);
		assertThat(CapeImageReader.read(file).frames().getFirst().getWidth()).isEqualTo(40);
	}

	/** Within every other limit, but every change to the framing would take most of a minute. */
	@Test
	void aGifWithTooManyPixelsInAllIsRefusedBeforeDecodingThem() throws Exception {
		List<Frame> frames = new ArrayList<>();
		for (int i = 0; i < 80; i++) {
			frames.add(new Frame(Color.RED, 0, 0, 1, 1, "doNotDispose", 4));
		}
		Path file = HostileImages.gifOnAScreenOf(TestImages.gif(dir.resolve("a.gif"), frames), 2048, 2048);

		assertTimeoutPreemptively(SOON, () -> assertThatThrownBy(() -> CapeImageReader.read(file))
			.isInstanceOf(CapeRejectedException.class).hasMessageContaining("píxeles"));
	}

	@Test
	void anOrdinaryProgressiveJpegIsRead() throws Exception {
		Path file = Files.write(dir.resolve("a.jpg"),
			HostileImages.progressiveJpeg(TestImages.solid(300, 480, Color.GREEN)));

		assertThat(CapeImageReader.read(file).frames().getFirst().getWidth()).isEqualTo(300);
	}

	@Test
	void aJpegDecodedOverAndOverIsRefused() throws Exception {
		byte[] jpeg = HostileImages.progressiveJpeg(TestImages.solid(300, 480, Color.GREEN));
		Path file = Files.write(dir.resolve("a.jpg"), HostileImages.repeatingLastScan(jpeg, 200));

		assertThatThrownBy(() -> CapeImageReader.read(file)).isInstanceOf(CapeRejectedException.class)
			.hasMessageContaining("pasadas");
	}

	@Test
	void aJpegMadeOfThousandsOfSegmentsIsRefused() throws Exception {
		byte[] jpeg = HostileImages.progressiveJpeg(TestImages.solid(30, 48, Color.GREEN));
		Path file = Files.write(dir.resolve("a.jpg"), HostileImages.withEmptySegments(jpeg, 5000));

		assertThatThrownBy(() -> CapeImageReader.read(file)).isInstanceOf(CapeRejectedException.class)
			.hasMessageContaining("partes");
	}

	/** Phones append videos and other pictures after the end of a photo: none of that is part of it. */
	@Test
	void whatComesAfterTheEndOfAJpegDoesNotCount() throws Exception {
		byte[] jpeg = HostileImages.progressiveJpeg(TestImages.solid(300, 480, Color.GREEN));
		byte[] video = new byte[200_000];
		new Random(1).nextBytes(video);
		for (int i = 0; i + 1 < video.length; i += 400) {
			video[i] = (byte) 0xFF;
			video[i + 1] = (byte) 0xDA;
		}
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		bytes.write(jpeg);
		bytes.write(video);
		Path file = Files.write(dir.resolve("a.jpg"), bytes.toByteArray());

		assertThat(CapeImageReader.read(file).frames()).hasSize(1);
	}

	private Path shortGif() throws IOException {
		return TestImages.gif(dir.resolve("a.gif"), List.of(
			new Frame(Color.RED, 0, 0, 10, 16, "doNotDispose", 20),
			new Frame(Color.BLUE, 0, 0, 10, 16, "doNotDispose", 5)));
	}
}
