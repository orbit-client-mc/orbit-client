package me.hazch.pvpclient.security.guard;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.ByteBuffer;

import org.junit.jupiter.api.Test;

class PngHeaderTest {

	private static byte[] png(int width, int height) {
		return ByteBuffer.allocate(PngHeader.HEADER_BYTES)
			.put(new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'})
			.putInt(13)
			.put(new byte[]{'I', 'H', 'D', 'R'})
			.putInt(width)
			.putInt(height)
			.array();
	}

	@Test
	void acceptsExactSize() {
		assertThat(PngHeader.hasSize(png(64, 64), 64, 64)).isTrue();
	}

	@Test
	void rejectsDecompressionBombBeforeDecoding() {
		assertThat(PngHeader.hasSize(png(60_000, 60_000), 64, 64)).isFalse();
	}

	@Test
	void rejectsNonPngAndTruncatedData() {
		byte[] notPng = png(64, 64);
		notPng[1] = 'X';

		assertThat(PngHeader.hasSize(notPng, 64, 64)).isFalse();
		assertThat(PngHeader.hasSize(new byte[10], 64, 64)).isFalse();
	}
}
