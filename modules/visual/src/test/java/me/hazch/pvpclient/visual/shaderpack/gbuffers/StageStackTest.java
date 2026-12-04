package me.hazch.pvpclient.visual.shaderpack.gbuffers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** The stages the game is drawing, entered and left by name. */
class StageStackTest {

	@Test
	void leavingAStageGoesBackToTheOneAroundIt() {
		StageStack<String> stack = new StageStack<>();
		stack.push(GeometryStage.SKY_BASIC, "skybasic");
		stack.push(GeometryStage.SKY_TEXTURED, "skytextured");

		assertThat(stack.exit(GeometryStage.SKY_TEXTURED)).isTrue();

		assertThat(stack.top()).hasValueSatisfying(frame -> assertThat(frame.payload()).isEqualTo("skybasic"));
	}

	@Test
	void leavingAnOuterStageAlsoEndsTheOnesEnteredInsideItAndNeverLeft() {
		StageStack<String> stack = new StageStack<>();
		stack.push(GeometryStage.ENTITIES, "entities");
		stack.push(GeometryStage.BLOCK, "block");

		assertThat(stack.exit(GeometryStage.ENTITIES)).isTrue();

		assertThat(stack.isEmpty()).isTrue();
	}

	@Test
	void leavingAStageThatWasNotEnteredChangesNothing() {
		StageStack<String> stack = new StageStack<>();
		stack.push(GeometryStage.ENTITIES, "entities");

		assertThat(stack.exit(GeometryStage.HAND)).isFalse();

		assertThat(stack.size()).isEqualTo(1);
	}

	@Test
	void theInnermostOfTheSameStageIsTheOneThatIsLeft() {
		StageStack<Integer> stack = new StageStack<>();
		stack.push(GeometryStage.ENTITIES, 1);
		stack.push(GeometryStage.BLOCK, 2);
		stack.push(GeometryStage.ENTITIES, 3);

		stack.exit(GeometryStage.ENTITIES);

		assertThat(stack.top()).hasValueSatisfying(frame -> assertThat(frame.payload()).isEqualTo(2));
	}

	@Test
	void aStageWithNoProgramIsStillAStage() {
		StageStack<String> stack = new StageStack<>();
		stack.push(GeometryStage.CLOUDS, null);

		assertThat(stack.top()).hasValueSatisfying(frame -> assertThat(frame.payload()).isNull());
		assertThat(stack.exit(GeometryStage.CLOUDS)).isTrue();
	}

	@Test
	void aLeakOfStagesIsRefusedInsteadOfGrowingWithoutEnd() {
		StageStack<String> stack = new StageStack<>();
		for (int i = 0; i < StageStack.MAX_DEPTH; i++) {
			stack.push(GeometryStage.ENTITIES, "x");
		}

		assertThatThrownBy(() -> stack.push(GeometryStage.ENTITIES, "x")).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void clearingEmptiesTheStack() {
		StageStack<String> stack = new StageStack<>();
		stack.push(GeometryStage.HAND, "hand");

		stack.clear();

		assertThat(stack.isEmpty()).isTrue();
		assertThat(stack.top()).isEmpty();
	}
}
