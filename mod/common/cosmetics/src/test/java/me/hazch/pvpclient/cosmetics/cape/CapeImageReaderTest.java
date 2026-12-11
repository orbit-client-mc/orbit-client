package me.hazch.pvpclient.cosmetics.cape;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import me.hazch.pvpclient.cosmetics.cape.TestImages.Frame;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CapeImageReaderTest {

	@TempDir
	Path dir;

	@Test
	void aPictureBecomesOneFaceCutFromItsCentre() throws Exception {
		BufferedImage picture = TestImages.solid(1600, 800, Color.RED);
		var graphics = picture.createGraphics();
		graphics.setColor(Color.BLUE);
		graphics.fillRect(550, 0, 500, 800);
		graphics.dispose();

		CapeImage cape = CapeImageReader.read(TestImages.write(dir.resolve("a.png"), picture, "png"));

		assertThat(cape.frames()).hasSize(1);
		BufferedImage face = cape.frames().getFirst();
		assertThat(face.getWidth()).isEqualTo(500);
		assertThat(face.getHeight()).isEqualTo(800);
		// Only the blue middle is left: nothing of the red sides.
		assertThat(rgb(face, 5, 400)).isEqualTo(Color.BLUE.getRGB());
		assertThat(rgb(face, 494, 400)).isEqualTo(Color.BLUE.getRGB());
	}

	@Test
	void readsAJpegAndReducesIt() throws Exception {
		Path file = TestImages.write(dir.resolve("a.jpg"), TestImages.solid(3000, 4000, Color.GREEN), "jpg");

		BufferedImage face = CapeImageReader.read(file).frames().getFirst();

		assertThat(face.getWidth()).isEqualTo(640);
		assertThat(face.getHeight()).isEqualTo(1024);
		assertThat(new Color(face.getRGB(320, 512)).getGreen()).isGreaterThan(240);
	}

	@Test
	void aPhotoTakenWithThePhoneUprightIsShownUpright() throws Exception {
		// Stored lying down: red on the left, which is the top once turned as its tag asks.
		BufferedImage stored = TestImages.solid(160, 100, Color.BLUE);
		var graphics = stored.createGraphics();
		graphics.setColor(Color.RED);
		graphics.fillRect(0, 0, 80, 100);
		graphics.dispose();

		BufferedImage face = CapeImageReader.read(TestImages.photo(dir.resolve("a.jpg"), stored, 6))
			.frames().getFirst();

		assertThat(face.getWidth()).isEqualTo(100);
		assertThat(face.getHeight()).isEqualTo(160);
		assertThat(new Color(face.getRGB(5, 20)).getRed()).isGreaterThan(240);
		assertThat(new Color(face.getRGB(95, 20)).getRed()).isGreaterThan(240);
		assertThat(new Color(face.getRGB(50, 140)).getBlue()).isGreaterThan(240);
	}

	@Test
	void aBigTurnedPhotoIsCutAndSizedAsItIsSeen() throws Exception {
		Path file = TestImages.photo(dir.resolve("a.jpg"), TestImages.solid(4000, 3000, Color.GREEN), 8);

		BufferedImage face = CapeImageReader.read(file).frames().getFirst();

		assertThat(face.getWidth()).isEqualTo(640);
		assertThat(face.getHeight()).isEqualTo(1024);
	}

	@Test
	void theChosenEndOfTheImageIsTheOneOnTheCape() throws Exception {
		Path file = TestImages.write(dir.resolve("a.png"), quarters(1600, 800), "png");

		BufferedImage left = CapeImageReader.read(file, new CapeFraming(100, 0, 50, 0)).frames().getFirst();
		BufferedImage right = CapeImageReader.read(file, new CapeFraming(100, 100, 50, 0)).frames().getFirst();

		assertThat(rgb(left, 20, 20)).isEqualTo(Color.RED.getRGB());
		assertThat(rgb(right, 480, 20)).isEqualTo(Color.GREEN.getRGB());
	}

	@Test
	void anImageZoomedOutHasTheBackgroundColourAroundIt() throws Exception {
		Path file = TestImages.write(dir.resolve("a.png"), quarters(1600, 800), "png");
		CapeFraming whole = new CapeFraming(CapeFraming.wholeZoom(1600, 800), 50, 50, 0x336699);

		BufferedImage face = CapeImageReader.read(file, whole).frames().getFirst();

		assertThat(rgb(face, 5, 5)).isEqualTo(0xFF336699);
		assertThat(rgb(face, 5, face.getHeight() - 5)).isEqualTo(0xFF336699);
		assertThat(rgb(face, 40, face.getHeight() / 2 - 20)).isEqualTo(Color.RED.getRGB());
		assertThat(rgb(face, face.getWidth() - 40, face.getHeight() / 2 + 20)).isEqualTo(Color.YELLOW.getRGB());
	}

	@Test
	void everyFrameOfAGifIsFramedTheSame() throws Exception {
		Path file = TestImages.gif(dir.resolve("a.gif"), List.of(
			new Frame(Color.RED, 0, 0, 100, 40, "doNotDispose", 10),
			new Frame(Color.BLUE, 0, 0, 100, 40, "doNotDispose", 10)));

		CapeImage cape = CapeImageReader.read(file,
			new CapeFraming(CapeFraming.wholeZoom(100, 40), 50, 0, 0xFFFFFF));

		for (int i = 0; i < 2; i++) {
			BufferedImage face = cape.frames().get(i);
			assertThat(rgb(face, 12, 1)).isEqualTo((i == 0 ? Color.RED : Color.BLUE).getRGB());
			assertThat(rgb(face, 12, face.getHeight() - 2)).isEqualTo(Color.WHITE.getRGB());
		}
	}

	/** Every way a phone may store a photo: whatever the way, the framing applies to what is seen. */
	@ParameterizedTest
	@ValueSource(ints = {1, 2, 3, 4, 5, 6, 7, 8})
	void aTurnedPhotoIsFramedAsItIsSeen(int orientation) throws Exception {
		Path file = TestImages.photo(dir.resolve("a.jpg"), quarters(640, 320), orientation);
		BufferedImage seen = ExifOrientation.apply(argb(quarters(640, 320)), orientation);
		// Zoomed on a corner of the picture as seen: that corner has one colour.
		CapeFraming corner = new CapeFraming(300, 0, 0, 0);

		BufferedImage face = CapeImageReader.read(file, corner).frames().getFirst();

		Color expected = new Color(seen.getRGB(2, 2));
		Color actual = new Color(face.getRGB(face.getWidth() / 2, face.getHeight() / 2));
		assertThat(Math.abs(actual.getRed() - expected.getRed())).isLessThan(20);
		assertThat(Math.abs(actual.getGreen() - expected.getGreen())).isLessThan(20);
		assertThat(Math.abs(actual.getBlue() - expected.getBlue())).isLessThan(20);
	}

	@Test
	void thePreviewIsTheWholeImageMadeSmaller() throws Exception {
		Path file = TestImages.write(dir.resolve("a.png"), quarters(4000, 2000), "png");

		CapePreview preview = CapeImageReader.preview(file);

		assertThat(preview.sourceWidth()).isEqualTo(4000);
		assertThat(preview.sourceHeight()).isEqualTo(2000);
		assertThat(preview.image().getWidth()).isEqualTo(CapeImageReader.PREVIEW_SIDE);
		assertThat(preview.image().getHeight()).isEqualTo(CapeImageReader.PREVIEW_SIDE / 2);
		assertThat(rgb(preview.image(), 10, 10)).isEqualTo(Color.RED.getRGB());
		assertThat(rgb(preview.image(), 1000, 500)).isEqualTo(Color.YELLOW.getRGB());
	}

	@Test
	void thePreviewOfATurnedPhotoIsUpright() throws Exception {
		Path file = TestImages.photo(dir.resolve("a.jpg"), TestImages.solid(160, 100, Color.BLUE), 6);

		CapePreview preview = CapeImageReader.preview(file);

		assertThat(preview.sourceWidth()).isEqualTo(100);
		assertThat(preview.sourceHeight()).isEqualTo(160);
		assertThat(preview.image().getWidth()).isEqualTo(100);
	}

	@Test
	void thePreviewOfAGifIsItsFirstFrame() throws Exception {
		Path file = TestImages.gif(dir.resolve("a.gif"), List.of(
			new Frame(Color.RED, 0, 0, 60, 40, "doNotDispose", 10),
			new Frame(Color.BLUE, 0, 0, 60, 40, "doNotDispose", 10)));

		CapePreview preview = CapeImageReader.preview(file);

		assertThat(preview.sourceWidth()).isEqualTo(60);
		assertThat(rgb(preview.image(), 30, 20)).isEqualTo(Color.RED.getRGB());
	}

	/** Red, green, blue and yellow quarters: top left, top right, bottom left, bottom right. */
	private static BufferedImage quarters(int width, int height) {
		BufferedImage image = TestImages.solid(width, height, Color.RED);
		var graphics = image.createGraphics();
		graphics.setColor(Color.GREEN);
		graphics.fillRect(width / 2, 0, width / 2, height / 2);
		graphics.setColor(Color.BLUE);
		graphics.fillRect(0, height / 2, width / 2, height / 2);
		graphics.setColor(Color.YELLOW);
		graphics.fillRect(width / 2, height / 2, width / 2, height / 2);
		graphics.dispose();
		return image;
	}

	private static BufferedImage argb(BufferedImage image) {
		BufferedImage copy = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
		var graphics = copy.createGraphics();
		graphics.drawImage(image, 0, 0, null);
		graphics.dispose();
		return copy;
	}

	@Test
	void aGifKeepsItsFramesAndDelays() throws Exception {
		Path file = TestImages.gif(dir.resolve("a.gif"), List.of(
			new Frame(Color.RED, 0, 0, 10, 16, "doNotDispose", 20),
			new Frame(Color.BLUE, 0, 0, 10, 16, "doNotDispose", 5)));

		CapeImage cape = CapeImageReader.read(file);

		assertThat(cape.delaysMillis()).containsExactly(200, 50);
		assertThat(rgb(cape.frames().get(0), 5, 8)).isEqualTo(Color.RED.getRGB());
		assertThat(rgb(cape.frames().get(1), 5, 8)).isEqualTo(Color.BLUE.getRGB());
	}

	@Test
	void aPartialFrameIsDrawnOverTheOnesBeforeIt() throws Exception {
		Path file = TestImages.gif(dir.resolve("a.gif"), List.of(
			new Frame(Color.RED, 0, 0, 10, 16, "doNotDispose", 10),
			new Frame(Color.BLUE, 2, 3, 4, 4, "doNotDispose", 10)));

		BufferedImage second = CapeImageReader.read(file).frames().get(1);

		assertThat(rgb(second, 3, 4)).isEqualTo(Color.BLUE.getRGB());
		assertThat(rgb(second, 8, 12)).isEqualTo(Color.RED.getRGB());
	}

	@Test
	void aFrameDisposedToTheBackgroundLeavesAHole() throws Exception {
		Path file = TestImages.gif(dir.resolve("a.gif"), List.of(
			new Frame(Color.RED, 0, 0, 10, 16, "doNotDispose", 10),
			new Frame(Color.BLUE, 2, 3, 4, 4, "restoreToBackgroundColor", 10),
			new Frame(Color.GREEN, 7, 10, 2, 2, "doNotDispose", 10)));

		BufferedImage third = CapeImageReader.read(file).frames().get(2);

		assertThat(third.getRGB(3, 4) >>> 24).isZero();
		assertThat(rgb(third, 8, 11)).isEqualTo(Color.GREEN.getRGB());
		assertThat(rgb(third, 0, 0)).isEqualTo(Color.RED.getRGB());
	}

	@Test
	void aFrameDisposedToThePreviousOneBringsItBack() throws Exception {
		Path file = TestImages.gif(dir.resolve("a.gif"), List.of(
			new Frame(Color.RED, 0, 0, 10, 16, "doNotDispose", 10),
			new Frame(Color.BLUE, 2, 3, 4, 4, "restoreToPrevious", 10),
			new Frame(Color.GREEN, 7, 10, 2, 2, "doNotDispose", 10)));

		BufferedImage third = CapeImageReader.read(file).frames().get(2);

		assertThat(rgb(third, 3, 4)).isEqualTo(Color.RED.getRGB());
	}

	@Test
	void aDelayOfNothingIsPlayedAsBrowsersPlayIt() throws Exception {
		Path file = TestImages.gif(dir.resolve("a.gif"), List.of(
			new Frame(Color.RED, 0, 0, 10, 16, "doNotDispose", 0),
			new Frame(Color.BLUE, 0, 0, 10, 16, "doNotDispose", 1),
			new Frame(Color.GREEN, 0, 0, 10, 16, "doNotDispose", 2)));

		assertThat(CapeImageReader.read(file).delaysMillis()).containsExactly(100, 100, 20);
	}

	@Test
	void aVeryLongGifLosesFramesButNotDuration() throws Exception {
		List<Frame> frames = new ArrayList<>();
		for (int i = 0; i < CapeFit.MAX_FRAMES * 2 + 1; i++) {
			frames.add(new Frame(i % 2 == 0 ? Color.RED : Color.BLUE, 0, 0, 5, 8, "doNotDispose", 4));
		}

		CapeImage cape = CapeImageReader.read(TestImages.gif(dir.resolve("a.gif"), frames));

		assertThat(cape.frames()).hasSizeLessThanOrEqualTo(CapeFit.MAX_FRAMES);
		assertThat(java.util.Arrays.stream(cape.delaysMillis()).sum()).isEqualTo(frames.size() * 40);
	}

	@Test
	void anImageClaimingAnEnormousSizeIsRefusedBeforeDecodingIt() throws IOException {
		Path file = TestImages.pngClaiming(dir.resolve("bomb.png"), 60_000, 60_000);

		assertThatThrownBy(() -> CapeImageReader.read(file)).isInstanceOf(CapeRejectedException.class)
			.hasMessageContaining("grande");
	}

	@Test
	void aFileOverTheSizeAllowedIsRefused() throws IOException {
		Path file = Files.write(dir.resolve("huge.png"), new byte[(int) CapeImageReader.MAX_FILE_BYTES + 1]);

		assertThatThrownBy(() -> CapeImageReader.read(file)).isInstanceOf(CapeRejectedException.class)
			.hasMessageContaining("20 MB");
	}

	@Test
	void somethingThatIsNotAnImageIsRefused() throws IOException {
		Path file = Files.writeString(dir.resolve("note.png"), "not a picture");

		assertThatThrownBy(() -> CapeImageReader.read(file)).isInstanceOf(CapeRejectedException.class);
	}

	@Test
	void aCutOffImageIsRefused() throws Exception {
		Path whole = TestImages.write(dir.resolve("whole.png"), TestImages.solid(200, 320, Color.RED), "png");
		byte[] bytes = Files.readAllBytes(whole);
		Path file = Files.write(dir.resolve("cut.png"), java.util.Arrays.copyOf(bytes, bytes.length / 2));

		assertThatThrownBy(() -> CapeImageReader.read(file)).isInstanceOf(CapeRejectedException.class);
	}

	@Test
	void anotherFormatIsRefusedEvenUnderAnAllowedName() throws Exception {
		Path file = TestImages.write(dir.resolve("actually-a-bmp.png"), TestImages.solid(10, 16, Color.RED), "bmp");

		assertThatThrownBy(() -> CapeImageReader.read(file)).isInstanceOf(CapeRejectedException.class);
	}

	private static int rgb(BufferedImage image, int x, int y) {
		return image.getRGB(x, y);
	}
}
