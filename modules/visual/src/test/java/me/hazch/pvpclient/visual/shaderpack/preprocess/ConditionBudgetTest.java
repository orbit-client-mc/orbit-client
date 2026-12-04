package me.hazch.pvpclient.visual.shaderpack.preprocess;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import me.hazch.pvpclient.visual.shaderpack.source.PackException;
import org.junit.jupiter.api.Test;

/** A file's conditions are cheap one by one; what is bounded here is what they cost together. */
class ConditionBudgetTest {

	private static final Duration LIMIT = Duration.ofSeconds(5);

	@Test
	void conditionsOfOneFileShareABudget() {
		ConditionEvaluator.Budget budget = new ConditionEvaluator.Budget(100);
		assertThatThrownBy(() -> {
			for (int i = 0; i < 1_000; i++) {
				ConditionEvaluator.evaluate("1 + 1 == 2", Map.of(), budget);
			}
		}).isInstanceOf(IllegalArgumentException.class).hasMessage(ConditionEvaluator.BUDGET_MESSAGE);
		assertThat(budget.isExhausted()).isTrue();
	}

	@Test
	void aFreshBudgetIsNotExhausted() {
		assertThat(new ConditionEvaluator.Budget().isExhausted()).isFalse();
	}

	@Test
	void evaluatingWithoutABudgetStillWorks() {
		assertThat(ConditionEvaluator.evaluate("2 > 1", Map.of())).isTrue();
	}

	@Test
	void commentOpenersWithNoEndAreLinearNotQuadratic() {
		String expression = "1 //" + "/* ".repeat(1_300);
		assertTimeoutPreemptively(LIMIT, () -> {
			for (int i = 0; i < 3_000; i++) {
				ConditionEvaluator.evaluate(expression, Map.of());
			}
		});
	}

	@Test
	void aBlockCommentCountsAsASpace() {
		assertThat(ConditionEvaluator.evaluate("1 /* x */ + 1 == 2", Map.of())).isTrue();
		assertThat(ConditionEvaluator.evaluate("/* a */ 3 /* b */ > 2", Map.of())).isTrue();
		assertThat(ConditionEvaluator.evaluate("1/**/+1==2", Map.of())).isTrue();
	}

	@Test
	void aCommentThatIsNeverClosedIsAnError() {
		assertThatThrownBy(() -> ConditionEvaluator.evaluate("1 /* x", Map.of())).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void manyExpensiveConditionsAreCutOffAndReportedOnce() {
		String text = expensiveConditions(3_000);
		List<String> problems = new ArrayList<>();
		assertTimeoutPreemptively(LIMIT, () -> PropertiesPreprocessor.process(text, Map.of(), problems));
		assertThat(problems).anyMatch(problem -> problem.contains("too many conditions"));
		assertThat(problems.stream().filter(problem -> problem.contains("too many conditions")).count()).isEqualTo(1);
		assertThat(problems.size()).isLessThanOrEqualTo(51);
	}

	@Test
	void strictModeFailsWhenTheBudgetRunsOut() {
		String text = expensiveConditions(3_000);
		assertThatThrownBy(() -> PropertiesPreprocessor.process(text, Map.of())).isInstanceOf(PackException.class);
	}

	@Test
	void problemsAreCleanedAndCapped() {
		StringBuilder text = new StringBuilder();
		for (int i = 0; i < 200; i++) {
			text.append("#if ").append(i).append(" §${jndi} \u001b[31m\n#endif\n");
		}
		List<String> problems = new ArrayList<>();
		PropertiesPreprocessor.process(text.toString(), Map.of(), problems);
		assertThat(problems).hasSize(51);
		assertThat(problems.get(50)).startsWith("More problems");
		assertThat(problems).noneMatch(problem -> problem.contains("§") || problem.contains("$") || problem.contains("\u001b"));
	}

	/** Each condition adds up 48 long macros: costly, but within the per-expression limit that used to be the only one. */
	private static String expensiveConditions(int count) {
		StringBuilder text = new StringBuilder();
		StringBuilder sum = new StringBuilder("A0");
		for (int i = 0; i < 48; i++) {
			text.append("#define A").append(i).append(' ').append("1+".repeat(1_500)).append("1\n");
			if (i > 0) {
				sum.append("+A").append(i);
			}
		}
		for (int i = 0; i < count; i++) {
			text.append("#if ").append(sum).append("\n#endif\n");
		}
		return text.toString();
	}
}
