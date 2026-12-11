package me.hazch.pvpclient.visual.post;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PostMathGradeTest {

	@Test
	void theDefaultsChangeNothing() {
		assertThat(PostMath.isNeutralGrade(0, 100, 100, 100, 0, 0, 0)).isTrue();
	}

	@Test
	void anyOneSettingAwayFromItsDefaultChangesThePicture() {
		assertThat(PostMath.isNeutralGrade(1, 100, 100, 100, 0, 0, 0)).as("brightness").isFalse();
		assertThat(PostMath.isNeutralGrade(0, 99, 100, 100, 0, 0, 0)).as("contrast").isFalse();
		assertThat(PostMath.isNeutralGrade(0, 100, 101, 100, 0, 0, 0)).as("gamma").isFalse();
		assertThat(PostMath.isNeutralGrade(0, 100, 100, 90, 0, 0, 0)).as("saturation").isFalse();
		assertThat(PostMath.isNeutralGrade(0, 100, 100, 100, 5, 0, 0)).as("vibrance").isFalse();
		assertThat(PostMath.isNeutralGrade(0, 100, 100, 100, 0, -3, 0)).as("temperature").isFalse();
		assertThat(PostMath.isNeutralGrade(0, 100, 100, 100, 0, 0, 2)).as("tint").isFalse();
	}
}
