package me.hazch.pvpclient.cosmetics.cape;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.zip.CRC32;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/** Valid images with something added that makes them expensive to read, made out of ones written on the spot. */
final class HostileImages {

	/** Where the first chunk after a PNG's header goes: its signature and IHDR take 33 bytes. */
	private static final int AFTER_PNG_HEADER = 33;
	/** A GIF's signature and screen description. */
	private static final int GIF_SCREEN_END = 13;
	private static final int SUB_BLOCK = 255;

	private HostileImages() {
	}

	/**
	 * A compressed text chunk, "zTXt" or "iTXt", whose data cannot be unpacked: reading it at all fails.
	 *
	 * @param imageType as BufferedImage takes it; an indexed one is saved with a palette
	 */
	static Path pngWithBrokenCompressedText(Path file, String chunk, int imageType) throws IOException {
		byte[] png = Files.readAllBytes(TestImages.write(file, new BufferedImage(10, 16, imageType), "png"));
		byte[] name = chunk.getBytes(StandardCharsets.US_ASCII);
		// A keyword and how the text is packed; the international kind also names a language and a translation.
		String start = chunk.equals("iTXt") ? "Comment\0\1\0\0\0" : "Comment\0\0";
		byte[] data = (start + "this is not deflated data").getBytes(StandardCharsets.US_ASCII);
		CRC32 crc = new CRC32();
		crc.update(name);
		crc.update(data);
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		DataOutputStream out = new DataOutputStream(bytes);
		out.write(png, 0, AFTER_PNG_HEADER);
		out.writeInt(data.length);
		out.write(name);
		out.write(data);
		out.writeInt((int) crc.getValue());
		out.write(png, AFTER_PNG_HEADER, png.length - AFTER_PNG_HEADER);
		return Files.write(file, bytes.toByteArray());
	}

	/** {@code count} comments with nothing in them, before the first frame. */
	static Path gifWithEmptyComments(Path gif, int count) throws IOException {
		ByteArrayOutputStream comments = new ByteArrayOutputStream();
		for (int i = 0; i < count; i++) {
			comments.write(new byte[] {0x21, (byte) 0xFE, 0});
		}
		return insertIntoGif(gif, comments.toByteArray());
	}

	/** One comment split into {@code blocks} full sub-blocks. */
	static Path gifWithLongComment(Path gif, int blocks) throws IOException {
		ByteArrayOutputStream comment = new ByteArrayOutputStream();
		comment.write(0x21);
		comment.write(0xFE);
		byte[] text = new byte[SUB_BLOCK];
		Arrays.fill(text, (byte) 'a');
		for (int i = 0; i < blocks; i++) {
			comment.write(SUB_BLOCK);
			comment.write(text);
		}
		comment.write(0);
		return insertIntoGif(gif, comment.toByteArray());
	}

	/** Says the picture the frames are placed on is of this size. */
	static Path gifOnAScreenOf(Path gif, int width, int height) throws IOException {
		byte[] bytes = Files.readAllBytes(gif);
		bytes[6] = (byte) width;
		bytes[7] = (byte) (width >> 8);
		bytes[8] = (byte) height;
		bytes[9] = (byte) (height >> 8);
		return Files.write(gif, bytes);
	}

	private static Path insertIntoGif(Path gif, byte[] extensions) throws IOException {
		byte[] bytes = Files.readAllBytes(gif);
		int packed = bytes[10] & 0xFF;
		int colours = (packed & 0x80) == 0 ? 0 : 3 << ((packed & 7) + 1);
		int at = GIF_SCREEN_END + colours;
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.write(bytes, 0, at);
		out.write(extensions);
		out.write(bytes, at, bytes.length - at);
		return Files.write(gif, out.toByteArray());
	}

	static byte[] progressiveJpeg(BufferedImage image) throws IOException {
		ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
		ImageWriteParam param = writer.getDefaultWriteParam();
		param.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ImageOutputStream out = ImageIO.createImageOutputStream(bytes)) {
			writer.setOutput(out);
			writer.write(null, new IIOImage(image, null, null), param);
		} finally {
			writer.dispose();
		}
		return bytes.toByteArray();
	}

	/** The last scan of a progressive JPEG written again and again: each one is decoded over the whole picture. */
	static byte[] repeatingLastScan(byte[] jpeg, int times) throws IOException {
		int end = jpeg.length - 2;
		int scan = end - 2;
		while (jpeg[scan] != (byte) 0xFF || jpeg[scan + 1] != (byte) 0xDA) {
			scan--;
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.write(jpeg, 0, end);
		for (int i = 0; i < times; i++) {
			out.write(jpeg, scan, end - scan);
		}
		out.write(jpeg, end, 2);
		return out.toByteArray();
	}

	/** {@code count} empty application segments right after the start. */
	static byte[] withEmptySegments(byte[] jpeg, int count) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.write(jpeg, 0, 2);
		for (int i = 0; i < count; i++) {
			out.write(new byte[] {(byte) 0xFF, (byte) 0xED, 0, 2});
		}
		out.write(jpeg, 2, jpeg.length - 2);
		return out.toByteArray();
	}
}
