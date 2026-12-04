package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MipStateTest {

	private static final int BUFFERS = DrawBuffers.MAX_TARGETS;

	@Test
	void aTextureThatWasNeverMadeNeedsItsMipmapsTheFirstTimeItIsRead() {
		MipState state = new MipState(BUFFERS);

		assertThat(state.takeIfStale(0, 0)).isTrue();
	}

	@Test
	void mipmapsAreMadeOnceForAsManyReadsAsThereAreBetweenWrites() {
		MipState state = new MipState(BUFFERS);
		state.takeIfStale(1, 0);

		assertThat(state.takeIfStale(1, 0)).isFalse();
		assertThat(state.takeIfStale(1, 0)).isFalse();
	}

	@Test
	void aWriteMakesTheMipmapsOldAgain() {
		MipState state = new MipState(BUFFERS);
		state.takeIfStale(1, 0);

		state.written(1, 0);

		assertThat(state.takeIfStale(1, 0)).isTrue();
	}

	@Test
	void theTwoTexturesOfABufferAreTrackedApart() {
		MipState state = new MipState(BUFFERS);
		state.takeIfStale(2, 0);
		state.takeIfStale(2, 1);

		state.written(2, 1);

		assertThat(state.takeIfStale(2, 0)).isFalse();
		assertThat(state.takeIfStale(2, 1)).isTrue();
	}

	@Test
	void writingTheWorldFramebufferMakesTheFirstTextureOfEveryBufferOld() {
		MipState state = new MipState(BUFFERS);
		for (int buffer = 0; buffer < BUFFERS; buffer++) {
			state.takeIfStale(buffer, 0);
			state.takeIfStale(buffer, 1);
		}

		state.writtenAll(0);

		for (int buffer = 0; buffer < BUFFERS; buffer++) {
			assertThat(state.takeIfStale(buffer, 0)).as("buffer %d slot 0", buffer).isTrue();
			assertThat(state.takeIfStale(buffer, 1)).as("buffer %d slot 1", buffer).isFalse();
		}
	}

	/**
	 * One frame of Bsl v10.1.1, from what its programs say they read and write ({@code DRAWBUFFERS} and the {@code colortexN}
	 * samplers of the default variants). Bsl asks for the mipmaps of colortex0, 1, 5 and 6.
	 */
	private record Pass(String name, Set<Integer> reads, List<Integer> writes) {
	}

	private static final Set<Integer> MIPMAPPED = Set.of(0, 1, 5, 6);
	private static final Pass DEFERRED = new Pass("deferred", Set.of(), List.of(4));
	private static final Pass DEFERRED1 = new Pass("deferred1", Set.of(0, 3, 4, 5, 6, 7), List.of(0, 4, 5, 6));
	private static final List<Pass> COMPOSITES = List.of(
		new Pass("composite", Set.of(0, 1, 6), List.of(0, 1, 5)),
		new Pass("composite1", Set.of(0, 1), List.of(0)),
		new Pass("composite2", Set.of(0), List.of(0)),
		new Pass("composite3", Set.of(0, 2), List.of(0, 2)),
		new Pass("composite4", Set.of(0), List.of(1)),
		new Pass("composite5", Set.of(0, 1, 2, 7), List.of(1, 2)),
		new Pass("composite6", Set.of(1), List.of(1)),
		new Pass("composite7", Set.of(1, 2, 3), List.of(1, 2)));
	private static final Pass FINAL = new Pass("final", Set.of(1), List.of());

	/** What the pipeline did before: after every write, and at the start of each group of passes, for every buffer asked for. */
	private static int eagerGenerations() {
		int generated = 0;
		PingPong state = PingPong.INITIAL;
		generated += MIPMAPPED.size(); // the start of the passes in the middle of the world
		for (Pass pass : List.of(DEFERRED, DEFERRED1)) {
			state = state.afterPass(pass.writes());
			generated += count(pass.writes(), MIPMAPPED);
		}
		for (int buffer : MIPMAPPED) {
			generated += state.mainSlot(buffer) != 0 ? 1 : 0; // returnToWorld copies back and makes them again
		}
		generated += MIPMAPPED.size(); // the start of the passes after the world
		for (Pass pass : COMPOSITES) {
			generated += count(pass.writes(), MIPMAPPED);
		}
		return generated;
	}

	private static int count(List<Integer> buffers, Set<Integer> among) {
		return (int) buffers.stream().filter(among::contains).count();
	}

	/** What the pipeline does now. Also checks that every read of a mipmapped buffer sees mipmaps made after its last write. */
	private static int lazyGenerations() {
		MipState tracker = new MipState(BUFFERS);
		int[][] writes = new int[BUFFERS][2];
		int[][] madeAt = new int[BUFFERS][2];
		int[] generated = {0};

		tracker.writtenAll(0);
		for (int buffer = 0; buffer < BUFFERS; buffer++) {
			writes[buffer][0]++;
		}
		PingPong state = PingPong.INITIAL;
		for (Pass pass : List.of(DEFERRED, DEFERRED1)) {
			state = runPass(pass, state, tracker, writes, madeAt, generated);
		}
		for (int buffer = 0; buffer < BUFFERS; buffer++) {
			if (state.mainSlot(buffer) != 0) {
				tracker.written(buffer, 0);
				writes[buffer][0]++;
			}
		}
		tracker.writtenAll(0);
		for (int buffer = 0; buffer < BUFFERS; buffer++) {
			writes[buffer][0]++;
		}
		state = PingPong.INITIAL;
		for (Pass pass : COMPOSITES) {
			state = runPass(pass, state, tracker, writes, madeAt, generated);
		}
		runPass(FINAL, state, tracker, writes, madeAt, generated);
		return generated[0];
	}

	private static PingPong runPass(Pass pass, PingPong state, MipState tracker, int[][] writes, int[][] madeAt, int[] generated) {
		for (int buffer : pass.reads()) {
			if (!MIPMAPPED.contains(buffer)) {
				continue;
			}
			int slot = state.mainSlot(buffer);
			if (tracker.takeIfStale(buffer, slot)) {
				generated[0]++;
				madeAt[buffer][slot] = writes[buffer][slot];
			}
			assertThat(madeAt[buffer][slot])
				.as("%s reads colortex%d with mipmaps made before its last write", pass.name(), buffer)
				.isEqualTo(writes[buffer][slot]);
		}
		for (int buffer : pass.writes()) {
			int slot = state.altSlot(buffer);
			tracker.written(buffer, slot);
			writes[buffer][slot]++;
		}
		return state.afterPass(pass.writes());
	}

	@Test
	void everyReadOfAMipmappedBufferSeesMipmapsMadeAfterItsLastWrite() {
		// runPass asserts this for every read of the frame.
		lazyGenerations();
	}

	@Test
	void aBslFrameMakesFewerMipmapsThanTheEagerWayDid() {
		assertThat(eagerGenerations()).isEqualTo(24);
		assertThat(lazyGenerations()).isEqualTo(15);
	}
}
