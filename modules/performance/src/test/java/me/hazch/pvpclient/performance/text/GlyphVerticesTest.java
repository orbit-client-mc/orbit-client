package me.hazch.pvpclient.performance.text;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.Random;

import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.VertexFormat;
import org.junit.jupiter.api.Test;

class GlyphVerticesTest {

	private static final int GL_QUADS = 7;

	@Test
	void plainGlyphsHoldTheSameBitsAsVanillasElementWrites() {
		float[][] quads = randomQuads(50, new Random(1));
		GlyphVertices packed = new GlyphVertices(false);
		for (float[] quad : quads) {
			packed.add(quad);
		}

		int[] vanilla = vanilla(DefaultVertexFormat.POSITION_TEX, quads, null);

		assertThat(drain(packed)).containsExactly(vanilla);
	}

	@Test
	void colouredGlyphsHoldTheSameBitsAsVanillasElementWrites() {
		Random random = new Random(2);
		float[][] quads = randomQuads(50, random);
		int[][] colours = new int[quads.length][];
		GlyphVertices packed = new GlyphVertices(true);
		for (int i = 0; i < quads.length; i++) {
			colours[i] = new int[] {random.nextInt(256), random.nextInt(256), random.nextInt(256), random.nextInt(256)};
			packed.add(quads[i], GlyphVertices.packColor(colours[i][0], colours[i][1], colours[i][2], colours[i][3]));
		}

		int[] vanilla = vanilla(DefaultVertexFormat.POSITION_TEX_COLOR, quads, colours);

		assertThat(drain(packed)).containsExactly(vanilla);
	}

	@Test
	void theVertexSizeMatchesTheFormat() {
		assertThat(new GlyphVertices(false).intsPerVertex()).isEqualTo(DefaultVertexFormat.POSITION_TEX.getIntSize());
		assertThat(new GlyphVertices(true).intsPerVertex()).isEqualTo(DefaultVertexFormat.POSITION_TEX_COLOR.getIntSize());
	}

	@Test
	void growsPastItsFirstArrayAndDrainingEmptiesIt() {
		GlyphVertices packed = new GlyphVertices(false);
		float[] quad = randomQuads(1, new Random(3))[0];
		for (int i = 0; i < 2000; i++) {
			packed.add(quad);
		}

		assertThat(packed.vertexCount()).isEqualTo(8000);
		int[] counted = {0};
		packed.drainTo((data, length, count) -> counted[0] = count);
		assertThat(counted[0]).isEqualTo(8000);
		assertThat(packed.isEmpty()).isTrue();
	}

	@Test
	void anEmptyBatchHandsNothingOn() {
		boolean[] called = {false};

		new GlyphVertices(true).drainTo((data, length, count) -> called[0] = true);

		assertThat(called[0]).isFalse();
	}

	@Test
	void mixingUpTheKindOfBatchFailsLoudly() {
		float[] quad = new float[16];

		assertThatThrownBy(() -> new GlyphVertices(false).add(quad, -1)).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> new GlyphVertices(true).add(quad)).isInstanceOf(IllegalStateException.class);
	}

	private static int[] drain(GlyphVertices packed) {
		int[][] out = new int[1][];
		packed.drainTo((data, length, count) -> out[0] = Arrays.copyOf(data, length));
		return out[0];
	}

	/** What vanilla's {@code vertex().texture()[.color()].nextVertex()} leaves in the buffer, as ints. */
	private static int[] vanilla(VertexFormat format, float[][] quads, int[][] colours) {
		BufferBuilder buffer = new BufferBuilder(1 << 16);
		buffer.begin(GL_QUADS, format);
		for (int q = 0; q < quads.length; q++) {
			float[] v = quads[q];
			for (int i = 0; i < 16; i += 4) {
				BufferBuilder vertex = buffer.vertex(v[i], v[i + 1], 0.0).texture(v[i + 2], v[i + 3]);
				if (colours != null) {
					vertex.color(colours[q][0], colours[q][1], colours[q][2], colours[q][3]);
				}
				vertex.nextVertex();
			}
		}
		buffer.end();
		ByteBuffer bytes = buffer.getBuffer();
		IntBuffer ints = bytes.asIntBuffer();
		int[] out = new int[ints.remaining()];
		ints.get(out);
		return out;
	}

	private static float[][] randomQuads(int count, Random random) {
		float[][] quads = new float[count][16];
		for (float[] quad : quads) {
			for (int i = 0; i < quad.length; i++) {
				quad[i] = (random.nextFloat() - 0.3F) * 300.0F;
			}
		}
		return quads;
	}
}
