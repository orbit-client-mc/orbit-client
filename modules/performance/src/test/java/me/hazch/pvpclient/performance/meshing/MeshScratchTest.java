package me.hazch.pvpclient.performance.meshing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.junit.jupiter.api.Test;

class MeshScratchTest {

	private static final BlockPos ORIGIN = new BlockPos(10, 64, -7);

	@Test
	void offsetsMatchVanilla() {
		MeshScratch scratch = new MeshScratch();
		for (Direction direction : Directions.ALL) {
			BlockPos expected = ORIGIN.offset(direction);

			assertThat(scratch.ringOffset(ORIGIN, direction)).isEqualTo(expected);
			assertThat(scratch.faceOffset(ORIGIN, direction)).isEqualTo(expected);
			assertThat(scratch.quadOffset(ORIGIN, direction)).isEqualTo(expected);
			assertThat(scratch.lightOffset(ORIGIN, direction)).isEqualTo(expected);
		}
	}

	@Test
	void ringPositionsTakenForOneFaceStayDistinct() {
		MeshScratch scratch = new MeshScratch();
		scratch.resetRing();
		Map<BlockPos, Boolean> seen = new IdentityHashMap<>();
		List<BlockPos> expected = new ArrayList<>();
		List<BlockPos> taken = new ArrayList<>();
		BlockPos from = ORIGIN;
		for (int i = 0; i < 15; i++) {
			Direction direction = Directions.ALL[i % Directions.ALL.length];
			BlockPos vanilla = from.offset(direction);
			BlockPos pos = scratch.ringOffset(from, direction);
			expected.add(vanilla);
			taken.add(pos);
			seen.put(pos, Boolean.TRUE);
			from = pos;
		}

		assertThat(seen).hasSize(15);
		for (int i = 0; i < taken.size(); i++) {
			assertThat(taken.get(i)).as("position %d still holds its value", i).isEqualTo(expected.get(i));
		}
	}

	@Test
	void chainedOffsetsReadTheSourceBeforeWriting() {
		MeshScratch scratch = new MeshScratch();
		scratch.resetRing();

		BlockPos first = scratch.ringOffset(ORIGIN, Direction.UP);
		BlockPos second = scratch.ringOffset(first, Direction.NORTH);

		assertThat(second).isEqualTo(ORIGIN.offset(Direction.UP).offset(Direction.NORTH));
		assertThat(first).isEqualTo(ORIGIN.offset(Direction.UP));
	}

	@Test
	void shapeStateComesBackCleared() {
		MeshScratch scratch = new MeshScratch();
		BitSet bits = scratch.shapeState();
		bits.set(0);
		bits.set(1);

		BitSet again = scratch.shapeState();

		assertThat(again).isSameAs(bits);
		assertThat(again.isEmpty()).isTrue();
	}

	@Test
	void directionsCacheHoldsEveryDirectionInVanillaOrder() {
		assertThat(Directions.ALL).containsExactly(Direction.values());
	}
}
