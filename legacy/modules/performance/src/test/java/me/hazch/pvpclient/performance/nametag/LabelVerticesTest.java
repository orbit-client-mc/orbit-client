package me.hazch.pvpclient.performance.nametag;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.ByteBuffer;

import org.junit.jupiter.api.Test;

class LabelVerticesTest {

	@Test
	void writesTheParticleLayout() {
		LabelVertices vertices = new LabelVertices();

		vertices.add(1.5f, -2f, 3f, 0.25f, 0.75f, 255, 128, 7, 255, 240, 16);

		ByteBuffer b = vertices.buffer();
		assertThat(vertices.count()).isEqualTo(1);
		assertThat(b.getFloat(0)).isEqualTo(1.5f);
		assertThat(b.getFloat(4)).isEqualTo(-2f);
		assertThat(b.getFloat(8)).isEqualTo(3f);
		assertThat(b.getFloat(LabelVertices.TEXTURE_OFFSET)).isEqualTo(0.25f);
		assertThat(b.getFloat(LabelVertices.TEXTURE_OFFSET + 4)).isEqualTo(0.75f);
		assertThat(Byte.toUnsignedInt(b.get(LabelVertices.COLOR_OFFSET))).isEqualTo(255);
		assertThat(Byte.toUnsignedInt(b.get(LabelVertices.COLOR_OFFSET + 1))).isEqualTo(128);
		assertThat(Byte.toUnsignedInt(b.get(LabelVertices.COLOR_OFFSET + 2))).isEqualTo(7);
		assertThat(Byte.toUnsignedInt(b.get(LabelVertices.COLOR_OFFSET + 3))).isEqualTo(255);
		assertThat(b.getShort(LabelVertices.LIGHT_OFFSET)).isEqualTo((short) 240);
		assertThat(b.getShort(LabelVertices.LIGHT_OFFSET + 2)).isEqualTo((short) 16);
	}

	@Test
	void setAlphaChangesOnlyTheAlphaOfEveryVertex() {
		LabelVertices vertices = new LabelVertices();
		vertices.add(0, 0, 0, 0, 0, 10, 20, 30, 255, 0, 0);
		vertices.add(0, 0, 0, 0, 0, 40, 50, 60, 255, 0, 0);

		vertices.setAlpha(0x20);

		ByteBuffer b = vertices.buffer();
		for (int i = 0; i < 2; i++) {
			int at = i * LabelVertices.STRIDE + LabelVertices.COLOR_OFFSET;
			assertThat(Byte.toUnsignedInt(b.get(at + 3))).isEqualTo(0x20);
		}
		assertThat(Byte.toUnsignedInt(b.get(LabelVertices.STRIDE + LabelVertices.COLOR_OFFSET))).isEqualTo(40);
	}

	@Test
	void growsWithoutLosingVertices() {
		LabelVertices vertices = new LabelVertices();
		for (int i = 0; i < 10_000; i++) {
			vertices.add(i, 0, 0, 0, 0, 0, 0, 0, 255, 0, 0);
		}

		assertThat(vertices.count()).isEqualTo(10_000);
		assertThat(vertices.buffer().getFloat(9_999 * LabelVertices.STRIDE)).isEqualTo(9_999f);
		assertThat(vertices.buffer().getFloat(0)).isZero();
	}
}
