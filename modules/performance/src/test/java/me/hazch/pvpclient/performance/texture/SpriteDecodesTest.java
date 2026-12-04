package me.hazch.pvpclient.performance.texture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import net.minecraft.client.resource.Resource;
import net.minecraft.client.resource.metadata.ResourceMetadataSection;
import net.minecraft.resource.Identifier;
import org.junit.jupiter.api.Test;

class SpriteDecodesTest {

	private static final int SPRITES = 40;

	private final List<Identifier> ids = IntStream.range(0, SPRITES).mapToObj(i -> new Identifier("test", "sprite" + i))
		.collect(Collectors.toList());
	private final List<Identifier> lookedUp = new ArrayList<>();

	private static byte[] png(int seed) throws IOException {
		BufferedImage image = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
		image.setRGB(0, 0, seed | 0xFF000000);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(image, "png", out);
		return out.toByteArray();
	}

	private static Resource resource(Identifier id, byte[] bytes) {
		InputStream stream = new ByteArrayInputStream(bytes);
		return new Resource() {
			@Override
			public Identifier getLocation() {
				return id;
			}

			@Override
			public InputStream asStream() {
				return stream;
			}

			@Override
			public boolean hasMetadata() {
				return false;
			}

			@Override
			public <T extends ResourceMetadataSection> T getMetadata(String name) {
				return null;
			}

			@Override
			public String getSourceName() {
				return "test";
			}
		};
	}

	private static SpriteDecodes.Decoder notExpected() {
		return stream -> {
			throw new AssertionError("vanilla decode not expected");
		};
	}

	private static BufferedImage strictRead(InputStream stream) throws IOException {
		BufferedImage image = ImageIO.read(stream);
		if (image == null) {
			throw new IOException("not an image");
		}
		return image;
	}

	private SpriteDecodes.Lookup lookup(Map<Identifier, byte[]> files) {
		return id -> {
			lookedUp.add(id);
			byte[] bytes = files.get(id);
			if (bytes == null) {
				throw new FileNotFoundException(id.toString());
			}
			return resource(id, bytes);
		};
	}

	private Map<Identifier, byte[]> files() throws IOException {
		Map<Identifier, byte[]> files = new HashMap<>();
		for (int i = 0; i < SPRITES; i++) {
			files.put(ids.get(i), png(i));
		}
		return files;
	}

	@Test
	void spritesComeBackInOrderWithTheirOwnPixels() throws IOException {
		SpriteDecodes decodes = new SpriteDecodes(ids, ImageIO::read);
		SpriteDecodes.Lookup lookup = lookup(files());
		for (int i = 0; i < SPRITES; i++) {
			Resource resource = decodes.lookup(ids.get(i), lookup);
			assertThat(resource.getLocation()).isEqualTo(ids.get(i));
			BufferedImage image = decodes.decode(resource.asStream(), notExpected());
			assertThat(image.getRGB(0, 0)).isEqualTo(i | 0xFF000000);
		}
		assertThat(lookedUp).as("each resource looked up once, in the load's order").containsExactlyElementsOf(ids);
	}

	@Test
	void aBrokenSpriteFailsAtItsOwnTurnOnly() throws IOException {
		Map<Identifier, byte[]> files = files();
		files.remove(ids.get(3));
		files.put(ids.get(5), new byte[] {1, 2, 3});
		SpriteDecodes decodes = new SpriteDecodes(ids, SpriteDecodesTest::strictRead);
		SpriteDecodes.Lookup lookup = lookup(files);
		for (int i = 0; i < SPRITES; i++) {
			Identifier id = ids.get(i);
			if (i == 3) {
				assertThatThrownBy(() -> decodes.lookup(id, lookup)).isInstanceOf(FileNotFoundException.class);
				continue;
			}
			Resource resource = decodes.lookup(id, lookup);
			if (i == 5) {
				assertThatThrownBy(() -> decodes.decode(resource.asStream(), notExpected())).isInstanceOf(IOException.class)
					.hasMessage("not an image");
				continue;
			}
			assertThat(decodes.decode(resource.asStream(), notExpected()).getRGB(0, 0)).isEqualTo(i | 0xFF000000);
		}
	}

	@Test
	void anUnexpectedLookupHandsEverythingBackToVanilla() throws IOException {
		Map<Identifier, byte[]> files = files();
		Identifier other = new Identifier("test", "other");
		files.put(other, png(99));
		SpriteDecodes decodes = new SpriteDecodes(ids, ImageIO::read);
		SpriteDecodes.Lookup lookup = lookup(files);
		Resource first = decodes.lookup(ids.get(0), lookup);
		assertThat(decodes.decode(first.asStream(), notExpected()).getRGB(0, 0)).isEqualTo(0xFF000000);

		Resource unexpected = decodes.lookup(other, lookup);
		assertThat(decodes.decode(unexpected.asStream(), ImageIO::read).getRGB(0, 0)).isEqualTo(99 | 0xFF000000);
		Resource next = decodes.lookup(ids.get(1), lookup);
		assertThat(decodes.decode(next.asStream(), ImageIO::read).getRGB(0, 0)).isEqualTo(1 | 0xFF000000);
	}

	@Test
	void aStreamThatIsNotThePrefetchedOneIsDecodedByVanilla() throws IOException {
		SpriteDecodes decodes = new SpriteDecodes(ids, ImageIO::read);
		decodes.lookup(ids.get(0), lookup(files()));
		InputStream other = new ByteArrayInputStream(png(7));
		assertThat(decodes.decode(other, ImageIO::read).getRGB(0, 0)).isEqualTo(7 | 0xFF000000);
	}
}
