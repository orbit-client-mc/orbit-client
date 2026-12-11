package me.hazch.pvpclient.cosmetics.cape;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.CRC32;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageOutputStream;

/** Small image files for the tests, written on the spot. */
final class TestImages {

	/** One frame of a GIF: a solid rectangle placed on the canvas. */
	record Frame(Color colour, int left, int top, int width, int height, String disposal, int centiseconds) {
	}

	private TestImages() {
	}

	static BufferedImage solid(int width, int height, Color colour) {
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		Graphics2D graphics = image.createGraphics();
		graphics.setColor(colour);
		graphics.fillRect(0, 0, width, height);
		graphics.dispose();
		return image;
	}

	static Path write(Path file, BufferedImage image, String format) throws IOException {
		if (!ImageIO.write(image, format, file.toFile())) {
			throw new IOException("No writer for " + format);
		}
		return file;
	}

	/** The first frame sets the canvas size, so it must be at its corner and the largest. */
	static Path gif(Path file, List<Frame> frames) throws IOException {
		ImageWriter writer = ImageIO.getImageWritersByFormatName("gif").next();
		// Interlaced, as it writes by default, it loses rows of images only a few pixels tall.
		ImageWriteParam param = writer.getDefaultWriteParam();
		param.setProgressiveMode(ImageWriteParam.MODE_DISABLED);
		try (ImageOutputStream out = ImageIO.createImageOutputStream(Files.newOutputStream(file))) {
			writer.setOutput(out);
			writer.prepareWriteSequence(null);
			for (Frame frame : frames) {
				BufferedImage image = new BufferedImage(frame.width(), frame.height(), BufferedImage.TYPE_BYTE_INDEXED);
				Graphics2D graphics = image.createGraphics();
				graphics.setColor(frame.colour());
				graphics.fillRect(0, 0, frame.width(), frame.height());
				graphics.dispose();
				writer.writeToSequence(new IIOImage(image, null, metadata(writer, image, frame)), param);
			}
			writer.endWriteSequence();
		} finally {
			writer.dispose();
		}
		return file;
	}

	private static IIOMetadata metadata(ImageWriter writer, BufferedImage image, Frame frame) throws IOException {
		IIOMetadata metadata = writer.getDefaultImageMetadata(ImageTypeSpecifier.createFromRenderedImage(image), null);
		String format = metadata.getNativeMetadataFormatName();
		IIOMetadataNode root = (IIOMetadataNode) metadata.getAsTree(format);

		IIOMetadataNode descriptor = child(root, "ImageDescriptor");
		descriptor.setAttribute("imageLeftPosition", Integer.toString(frame.left()));
		descriptor.setAttribute("imageTopPosition", Integer.toString(frame.top()));

		IIOMetadataNode control = child(root, "GraphicControlExtension");
		control.setAttribute("disposalMethod", frame.disposal());
		control.setAttribute("userInputFlag", "FALSE");
		control.setAttribute("transparentColorFlag", "FALSE");
		control.setAttribute("delayTime", Integer.toString(frame.centiseconds()));
		control.setAttribute("transparentColorIndex", "0");

		metadata.setFromTree(format, root);
		return metadata;
	}

	private static IIOMetadataNode child(IIOMetadataNode parent, String name) {
		for (int i = 0; i < parent.getLength(); i++) {
			if (parent.item(i).getNodeName().equals(name)) {
				return (IIOMetadataNode) parent.item(i);
			}
		}
		IIOMetadataNode node = new IIOMetadataNode(name);
		parent.appendChild(node);
		return node;
	}

	/** The data of an Exif segment holding one tag: the orientation. */
	static byte[] exif(ByteOrder order, int orientation) {
		ByteBuffer data = ByteBuffer.allocate(32);
		data.put("Exif\0\0".getBytes(StandardCharsets.US_ASCII));
		data.order(order);
		data.put((order == ByteOrder.BIG_ENDIAN ? "MM" : "II").getBytes(StandardCharsets.US_ASCII));
		data.putShort((short) 42).putInt(8).putShort((short) 1);
		data.putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) orientation).putShort((short) 0);
		data.putInt(0);
		return data.array();
	}

	/** A JPEG laid out as a phone writes it: the Exif segment first, in place of the one ImageIO puts there. */
	static Path photo(Path file, BufferedImage image, int orientation) throws IOException {
		ByteArrayOutputStream encoded = new ByteArrayOutputStream();
		ImageIO.write(image, "jpg", encoded);
		byte[] jpeg = encoded.toByteArray();
		boolean hasJfif = (jpeg[3] & 0xFF) == 0xE0;
		int rest = hasJfif ? 4 + ((jpeg[4] & 0xFF) << 8 | jpeg[5] & 0xFF) : 2;

		byte[] data = exif(ByteOrder.BIG_ENDIAN, orientation);
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		DataOutputStream out = new DataOutputStream(bytes);
		out.writeShort(0xFFD8);
		out.writeShort(0xFFE1);
		out.writeShort(data.length + 2);
		out.write(data);
		out.write(jpeg, rest, jpeg.length - rest);
		return Files.write(file, bytes.toByteArray());
	}

	/** A tiny file whose header claims an enormous picture. */
	static Path pngClaiming(Path file, int width, int height) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		DataOutputStream out = new DataOutputStream(bytes);
		out.writeLong(0x89504E470D0A1A0AL);
		ByteArrayOutputStream header = new ByteArrayOutputStream();
		DataOutputStream fields = new DataOutputStream(header);
		fields.writeInt(width);
		fields.writeInt(height);
		fields.write(new byte[] {8, 2, 0, 0, 0});
		chunk(out, "IHDR", header.toByteArray());
		chunk(out, "IDAT", new byte[8]);
		chunk(out, "IEND", new byte[0]);
		return Files.write(file, bytes.toByteArray());
	}

	private static void chunk(DataOutputStream out, String type, byte[] data) throws IOException {
		byte[] name = type.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
		CRC32 crc = new CRC32();
		crc.update(name);
		crc.update(data);
		out.writeInt(data.length);
		out.write(name);
		out.write(data);
		out.writeInt((int) crc.getValue());
	}
}
