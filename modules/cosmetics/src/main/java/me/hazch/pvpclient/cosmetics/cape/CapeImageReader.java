package me.hazch.pvpclient.cosmetics.cape;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;

import org.w3c.dom.NodeList;

/**
 * Reads a PNG, JPG or GIF into a {@link CapeImage}. Any file at all may be put in the folder, or arrive from a link:
 * sizes are checked before anything is decoded, and the extras a file carries (comments, text) are never read, so a
 * small file cannot use up the memory or keep the reader busy for long. Slow for large files; call it off the render
 * thread. The limits are listed in {@code docs/plan-capas.md}.
 */
public final class CapeImageReader {

	public static final long MAX_FILE_BYTES = 20L * 1024 * 1024;
	/** The longest side of the editor's preview. */
	public static final int PREVIEW_SIDE = 1024;
	private static final long MAX_STILL_PIXELS = 64_000_000;
	/** Whole rows are held while decoding, however little of the image is kept. */
	private static final int MAX_STILL_SIDE = 16_384;
	/** All the frames of a GIF put together: every change to the framing goes through them again. */
	private static final long MAX_GIF_PIXELS = 300_000_000;
	private static final int MAX_GIF_SIDE = 2048;
	private static final int MAX_GIF_FRAMES = 1000;
	/** GIF delays are in hundredths of a second; browsers play 0 and 1 as 10. */
	private static final int TOO_SHORT_DELAY = 1;
	private static final int REPLACEMENT_DELAY = 10;
	private static final int MILLIS_PER_DELAY_UNIT = 10;
	private static final Set<String> FORMATS = Set.of("png", "jpeg", "gif");

	private CapeImageReader() {
	}

	public static CapeImage read(Path file) throws CapeRejectedException {
		return read(file, CapeFraming.CENTERED);
	}

	public static CapeImage read(Path file, CapeFraming framing) throws CapeRejectedException {
		return open(file, (reader, isGif, orientation) -> isGif
			? readGif(reader, framing) : readStill(reader, orientation, framing));
	}

	/** The whole image for the editor to draw; a GIF's first frame. */
	public static CapePreview preview(Path file) throws CapeRejectedException {
		return open(file, (reader, isGif, orientation) -> isGif
			? previewGif(reader) : previewStill(reader, orientation));
	}

	/** What to do with a file once it is known to be an image of an allowed kind. */
	private interface Decoding<T> {
		T decode(ImageReader reader, boolean isGif, int orientation) throws IOException, CapeRejectedException;
	}

	private static <T> T open(Path file, Decoding<T> decoding) throws CapeRejectedException {
		try {
			byte[] data = bytes(file);
			// From memory: read byte by byte from the file, some files take minutes, and it stays locked meanwhile.
			try (ImageInputStream in = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
				Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
				if (!readers.hasNext()) {
					throw new CapeRejectedException("no es una imagen PNG, JPG o GIF");
				}
				ImageReader reader = readers.next();
				try {
					String format = reader.getFormatName().toLowerCase(Locale.ROOT);
					if (!FORMATS.contains(format)) {
						throw new CapeRejectedException("no es una imagen PNG, JPG o GIF");
					}
					int orientation = format.equals("jpeg")
						? JpegStructure.orientationOf(data) : ExifOrientation.UPRIGHT;
					// Without the extras: a PNG's compressed text unpacks without limit. A GIF's frames keep their
					// place, delay and disposal.
					reader.setInput(in, false, true);
					return decoding.decode(reader, format.equals("gif"), orientation);
				} finally {
					reader.dispose();
				}
			}
		} catch (IOException | RuntimeException e) {
			// ImageIO reports damaged files, and the ones it cannot handle (CMYK JPG), with either kind.
			throw new CapeRejectedException("el archivo está dañado o su formato no se puede leer", e);
		} catch (OutOfMemoryError e) {
			// Only what this image asked for was being allocated, and it is free again here. Said, rather than lost.
			throw new CapeRejectedException("no hay memoria suficiente para abrir esta imagen", e);
		}
	}

	/** The whole file, read only as far as it may be large: it can grow while it is read. */
	private static byte[] bytes(Path file) throws IOException, CapeRejectedException {
		try (InputStream in = Files.newInputStream(file)) {
			byte[] data = in.readNBytes((int) MAX_FILE_BYTES + 1);
			if (data.length > MAX_FILE_BYTES) {
				throw new CapeRejectedException("pesa más de 20 MB");
			}
			return data;
		}
	}

	private static CapeImage readStill(ImageReader reader, int orientation, CapeFraming framing)
			throws IOException, CapeRejectedException {
		int width = reader.getWidth(0);
		int height = reader.getHeight(0);
		requireStillSize(width, height);
		// What to cut is decided on the picture as it is seen, then looked for in the picture as it is stored.
		boolean swapped = ExifOrientation.swapsSides(orientation);
		CapeFit fit = CapeFit.of(swapped ? height : width, swapped ? width : height, 1, framing);
		Rectangle cut = ExifOrientation.stored(
			new Rectangle(fit.cropX(), fit.cropY(), fit.cropWidth(), fit.cropHeight()), orientation, width, height);
		BufferedImage part = region(reader, cut, swapped ? fit.targetHeight() : fit.targetWidth(),
			swapped ? fit.targetWidth() : fit.targetHeight());
		BufferedImage face = placed(ExifOrientation.apply(part, orientation), fit, framing);
		return new CapeImage(List.of(face), new int[] {0});
	}

	private static CapePreview previewStill(ImageReader reader, int orientation)
			throws IOException, CapeRejectedException {
		int width = reader.getWidth(0);
		int height = reader.getHeight(0);
		requireStillSize(width, height);
		double shrink = Math.min(1, (double) PREVIEW_SIDE / Math.max(width, height));
		BufferedImage small = region(reader, new Rectangle(width, height),
			Math.max(1, (int) Math.round(width * shrink)), Math.max(1, (int) Math.round(height * shrink)));
		boolean swapped = ExifOrientation.swapsSides(orientation);
		return new CapePreview(ExifOrientation.apply(small, orientation), swapped ? height : width,
			swapped ? width : height);
	}

	private static void requireStillSize(int width, int height) throws CapeRejectedException {
		if (width < 1 || height < 1 || width > MAX_STILL_SIDE || height > MAX_STILL_SIDE
				|| (long) width * height > MAX_STILL_PIXELS) {
			throw new CapeRejectedException(
				"la imagen es demasiado grande (máximo 64 megapíxeles y " + MAX_STILL_SIDE + " por lado)");
		}
	}

	/** Part of a still image, at the given size. */
	private static BufferedImage region(ImageReader reader, Rectangle part, int width, int height)
			throws IOException {
		ImageReadParam param = reader.getDefaultReadParam();
		param.setSourceRegion(part);
		// Skipping pixels saves memory but looks rough, so at least twice the final size is decoded and averaged.
		int skip = Math.max(1, Math.min(part.width / (2 * width), part.height / (2 * height)));
		param.setSourceSubsampling(skip, skip, 0, 0);
		return scaled(reader.read(0, param), width, height);
	}

	/** The part that shows, put on the cape's face; the room it leaves gets the background colour. */
	private static BufferedImage placed(BufferedImage part, CapeFit fit, CapeFraming framing) {
		if (fit.coversTheCape()) {
			return part;
		}
		BufferedImage face = new BufferedImage(fit.width(), fit.height(), BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = face.createGraphics();
		graphics.setColor(new Color(framing.backgroundRgb() & 0xFFFFFF));
		graphics.fillRect(0, 0, fit.width(), fit.height());
		// In place of the background, so that what is see-through in the image stays so, as when it fills the cape.
		graphics.setComposite(AlphaComposite.Src);
		graphics.drawImage(part, fit.targetX(), fit.targetY(), null);
		graphics.dispose();
		return face;
	}

	private static CapePreview previewGif(ImageReader reader) throws IOException, CapeRejectedException {
		int[] screen = screenSize(reader);
		requireGifSide(screen[0], screen[1]);
		requireGifSide(reader.getWidth(0), reader.getHeight(0));
		GifControl control = GifControl.of(reader.getImageMetadata(0));
		BufferedImage canvas = new BufferedImage(screen[0], screen[1], BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = canvas.createGraphics();
		graphics.drawImage(reader.read(0), control.left(), control.top(), null);
		graphics.dispose();
		double shrink = Math.min(1, (double) PREVIEW_SIDE / Math.max(screen[0], screen[1]));
		return new CapePreview(scaled(canvas, Math.max(1, (int) Math.round(screen[0] * shrink)),
			Math.max(1, (int) Math.round(screen[1] * shrink))), screen[0], screen[1]);
	}

	private static CapeImage readGif(ImageReader reader, CapeFraming framing)
			throws IOException, CapeRejectedException {
		int[] screen = screenSize(reader);
		requireGifSide(screen[0], screen[1]);
		int count = reader.getNumImages(true);
		if (count < 1 || count > MAX_GIF_FRAMES) {
			throw new CapeRejectedException("el GIF debe tener entre 1 y " + MAX_GIF_FRAMES + " fotogramas");
		}
		requireGifFrames(reader, count, screen);
		// With too many frames, one in every few is kept and shows for the time of those it replaces.
		int step = (count + CapeFit.MAX_FRAMES - 1) / CapeFit.MAX_FRAMES;
		CapeFit fit = CapeFit.of(screen[0], screen[1], (count + step - 1) / step, framing);

		BufferedImage canvas = new BufferedImage(screen[0], screen[1], BufferedImage.TYPE_INT_ARGB);
		List<BufferedImage> faces = new ArrayList<>();
		List<Integer> delays = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			GifControl control = GifControl.of(reader.getImageMetadata(i));
			BufferedImage before = control.disposal().equals("restoreToPrevious") ? copy(canvas) : null;
			BufferedImage part = reader.read(i);
			Graphics2D graphics = canvas.createGraphics();
			graphics.drawImage(part, control.left(), control.top(), null);
			graphics.dispose();

			if (i % step == 0) {
				BufferedImage shown = scaled(
					canvas.getSubimage(fit.cropX(), fit.cropY(), fit.cropWidth(), fit.cropHeight()),
					fit.targetWidth(), fit.targetHeight());
				faces.add(placed(shown, fit, framing));
				delays.add(control.delayMillis());
			} else {
				delays.set(delays.size() - 1, delays.getLast() + control.delayMillis());
			}

			if (before != null) {
				canvas = before;
			} else if (control.disposal().equals("restoreToBackgroundColor")) {
				clear(canvas, control.left(), control.top(), part.getWidth(), part.getHeight());
			}
		}
		return new CapeImage(faces, delays.stream().mapToInt(Integer::intValue).toArray());
	}

	private static void requireGifSide(int width, int height) throws CapeRejectedException {
		if (width < 1 || height < 1 || width > MAX_GIF_SIDE || height > MAX_GIF_SIDE) {
			throw new CapeRejectedException("el GIF es demasiado grande (máximo " + MAX_GIF_SIDE + "x" + MAX_GIF_SIDE + ")");
		}
	}

	/** Every frame is looked at before the first is decoded. */
	private static void requireGifFrames(ImageReader reader, int count, int[] screen)
			throws IOException, CapeRejectedException {
		long pixels = 0;
		for (int i = 0; i < count; i++) {
			int width = reader.getWidth(i);
			int height = reader.getHeight(i);
			requireGifSide(width, height);
			// A frame costs at least the whole picture it is placed on.
			pixels += Math.max((long) screen[0] * screen[1], (long) width * height);
			if (pixels > MAX_GIF_PIXELS) {
				throw new CapeRejectedException(
					"el GIF tiene demasiados píxeles entre todos sus fotogramas: hazlo más corto o más pequeño");
			}
		}
	}

	/** The size of the picture the frames are placed on; the first frame's when the file does not say. */
	private static int[] screenSize(ImageReader reader) throws IOException {
		IIOMetadata stream = reader.getStreamMetadata();
		if (stream != null) {
			IIOMetadataNode root = (IIOMetadataNode) stream.getAsTree(stream.getNativeMetadataFormatName());
			NodeList found = root.getElementsByTagName("LogicalScreenDescriptor");
			if (found.getLength() > 0) {
				IIOMetadataNode screen = (IIOMetadataNode) found.item(0);
				int width = Integer.parseInt(screen.getAttribute("logicalScreenWidth"));
				int height = Integer.parseInt(screen.getAttribute("logicalScreenHeight"));
				if (width > 0 && height > 0) {
					return new int[] {width, height};
				}
			}
		}
		return new int[] {reader.getWidth(0), reader.getHeight(0)};
	}

	/** Where a frame goes, how long it shows and what becomes of it afterwards. */
	private record GifControl(int left, int top, int delayMillis, String disposal) {

		static GifControl of(IIOMetadata metadata) throws IOException {
			IIOMetadataNode root = (IIOMetadataNode) metadata.getAsTree(metadata.getNativeMetadataFormatName());
			IIOMetadataNode place = first(root, "ImageDescriptor");
			IIOMetadataNode control = first(root, "GraphicControlExtension");
			int delay = control == null ? 0 : Integer.parseInt(control.getAttribute("delayTime"));
			return new GifControl(
				place == null ? 0 : Integer.parseInt(place.getAttribute("imageLeftPosition")),
				place == null ? 0 : Integer.parseInt(place.getAttribute("imageTopPosition")),
				(delay <= TOO_SHORT_DELAY ? REPLACEMENT_DELAY : delay) * MILLIS_PER_DELAY_UNIT,
				control == null ? "none" : control.getAttribute("disposalMethod"));
		}

		private static IIOMetadataNode first(IIOMetadataNode root, String name) {
			NodeList found = root.getElementsByTagName(name);
			return found.getLength() == 0 ? null : (IIOMetadataNode) found.item(0);
		}
	}

	private static BufferedImage copy(BufferedImage image) {
		return scaled(image, image.getWidth(), image.getHeight());
	}

	private static void clear(BufferedImage canvas, int left, int top, int width, int height) {
		Graphics2D graphics = canvas.createGraphics();
		graphics.setComposite(AlphaComposite.Clear);
		graphics.fillRect(left, top, width, height);
		graphics.dispose();
	}

	/** A new image of the given size. Large reductions go by halves, which averages every pixel in. */
	private static BufferedImage scaled(BufferedImage image, int width, int height) {
		BufferedImage current = image;
		while (current.getWidth() >= 2 * width && current.getHeight() >= 2 * height
				&& (current.getWidth() > 2 * width || current.getHeight() > 2 * height)) {
			current = drawn(current, current.getWidth() / 2, current.getHeight() / 2);
		}
		return drawn(current, width, height);
	}

	private static BufferedImage drawn(BufferedImage image, int width, int height) {
		BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = result.createGraphics();
		graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		graphics.drawImage(image, 0, 0, width, height, null);
		graphics.dispose();
		return result;
	}
}
