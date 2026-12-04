package me.hazch.pvpclient.visual.shaderpack.source;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PackTextTest {

	@Test
	void ordinaryTextIsKept() {
		assertThat(PackText.clean("line 3: Unexpected ')' in: A && (B || C)", 200)).isEqualTo("line 3: Unexpected ')' in: A && (B || C)");
	}

	@Test
	void unsafeCharactersBecomeQuestionMarks() {
		// colour prefix, dollar, escape, NUL, right-to-left override, line and paragraph separators, a private-use character
		String dirty = "a§b$c\u001bd\u0000e‮f g hi";
		assertThat(PackText.clean(dirty, 200)).isEqualTo("a?b?c?d?e?f?g?h?i");
	}

	@Test
	void longTextIsCutAndMarked() {
		String cut = PackText.clean("x".repeat(500), 50);
		assertThat(cut).hasSize(53).endsWith("...");
	}

	@Test
	void problemsAreKeptUpToTheLimitThenOneNote() {
		List<String> problems = new ArrayList<>();
		for (int i = 0; i < 500; i++) {
			PackText.addProblem(problems, "problem " + i);
		}
		assertThat(problems).hasSize(PackText.MAX_PROBLEMS + 1);
		assertThat(problems.get(0)).isEqualTo("problem 0");
		assertThat(problems.get(PackText.MAX_PROBLEMS)).startsWith("More problems");
	}

	@Test
	void eachProblemIsCleanedAndShortened() {
		List<String> problems = new ArrayList<>();
		PackText.addProblem(problems, "§" + "y".repeat(1_000));
		assertThat(problems.get(0)).startsWith("?y").hasSize(PackText.MAX_PROBLEM_LENGTH + 3);
	}
}
