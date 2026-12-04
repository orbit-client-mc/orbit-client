package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class PingPongTest {

	@Test
	void everyBufferStartsReadingItsFirstTexture() {
		for (int buffer = 0; buffer < DrawBuffers.MAX_TARGETS; buffer++) {
			assertThat(PingPong.INITIAL.mainSlot(buffer)).isZero();
			assertThat(PingPong.INITIAL.altSlot(buffer)).isEqualTo(1);
		}
	}

	@Test
	void aPassSwapsOnlyTheBuffersItWrote() {
		PingPong after = PingPong.INITIAL.afterPass(List.of(0, 3));
		assertThat(after.mainSlot(0)).isEqualTo(1);
		assertThat(after.mainSlot(3)).isEqualTo(1);
		assertThat(after.mainSlot(1)).isZero();
		assertThat(after.altSlot(0)).isZero();
	}

	@Test
	void whatOnePassWritesTheNextOneReads() {
		PingPong first = PingPong.INITIAL;
		int written = first.altSlot(0);
		PingPong second = first.afterPass(List.of(0));
		assertThat(second.mainSlot(0)).isEqualTo(written);
	}

	@Test
	void writingTheSameBufferTwiceInARowComesBackToTheStart() {
		PingPong twice = PingPong.INITIAL.afterPass(List.of(0)).afterPass(List.of(0));
		assertThat(twice).isEqualTo(PingPong.INITIAL);
	}

	@Test
	void aBufferListedTwiceInOnePassSwapsOnce() {
		assertThat(PingPong.INITIAL.afterPass(List.of(2, 2)).mainSlot(2)).isEqualTo(1);
	}

	@Test
	void theOriginalIsNotChanged() {
		PingPong.INITIAL.afterPass(List.of(0));
		assertThat(PingPong.INITIAL.mainSlot(0)).isZero();
	}
}
