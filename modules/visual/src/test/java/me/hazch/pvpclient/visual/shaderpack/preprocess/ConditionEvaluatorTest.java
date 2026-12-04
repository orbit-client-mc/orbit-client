package me.hazch.pvpclient.visual.shaderpack.preprocess;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;

class ConditionEvaluatorTest {

	private static boolean test(String expression, Map<String, String> macros) {
		return ConditionEvaluator.evaluate(expression, macros);
	}

	@Test
	void numbersAreTrueWhenNotZero() {
		assertThat(test("1", Map.of())).isTrue();
		assertThat(test("0", Map.of())).isFalse();
		assertThat(test("0x10", Map.of())).isTrue();
	}

	@Test
	void undefinedNamesAreZero() {
		assertThat(test("MISSING", Map.of())).isFalse();
		assertThat(test("!MISSING", Map.of())).isTrue();
	}

	@Test
	void definedChecksTheMacroNotItsValue() {
		Map<String, String> macros = Map.of("ZERO", "0");
		assertThat(test("defined(ZERO)", macros)).isTrue();
		assertThat(test("defined ZERO", macros)).isTrue();
		assertThat(test("defined(OTHER)", macros)).isFalse();
		assertThat(test("!defined(OTHER)", macros)).isTrue();
	}

	@Test
	void comparesMacroValues() {
		Map<String, String> macros = Map.of("MC_VERSION", "10809");
		assertThat(test("MC_VERSION >= 10800", macros)).isTrue();
		assertThat(test("MC_VERSION < 10800", macros)).isFalse();
		assertThat(test("MC_VERSION == 10809", macros)).isTrue();
		assertThat(test("MC_VERSION != 10809", macros)).isFalse();
	}

	@Test
	void andBindsTighterThanOr() {
		assertThat(test("1 || 0 && 0", Map.of())).isTrue();
		assertThat(test("(1 || 0) && 0", Map.of())).isFalse();
	}

	@Test
	void arithmeticFollowsPrecedence() {
		assertThat(test("2 + 3 * 4 == 14", Map.of())).isTrue();
		assertThat(test("(2 + 3) * 4 == 20", Map.of())).isTrue();
		assertThat(test("10 % 4 == 2", Map.of())).isTrue();
		assertThat(test("-1 < 0", Map.of())).isTrue();
	}

	@Test
	void emptyMacroCountsAsOne() {
		assertThat(test("SSAO", Map.of("SSAO", ""))).isTrue();
	}

	@Test
	void macrosCanPointAtOtherMacros() {
		assertThat(test("QUALITY == 2", Map.of("QUALITY", "HIGH", "HIGH", "2"))).isTrue();
	}

	@Test
	void trailingCommentsAreIgnored() {
		assertThat(test("1 // always", Map.of())).isTrue();
	}

	@Test
	void blockCommentsInsideAnExpressionAreIgnored() {
		assertThat(test("1 /* the answer */ && 1", Map.of())).isTrue();
		assertThat(test("0 /* && 1 */", Map.of())).isFalse();
	}

	@Test
	void reasonableNestingIsAccepted() {
		assertThat(test("(".repeat(30) + "1" + ")".repeat(30), Map.of())).isTrue();
		assertThat(test("!".repeat(31) + "1", Map.of())).isFalse();
	}

	@Test
	void absurdNestingIsRefusedInsteadOfOverflowingTheStack() {
		String parentheses = "(".repeat(200) + "1" + ")".repeat(200);
		String bangs = "!".repeat(1000) + "1";
		String minuses = "-".repeat(1000) + "1";
		for (String expression : new String[] {parentheses, bangs, minuses}) {
			assertThatThrownBy(() -> test(expression, Map.of()))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("deeply");
		}
	}

	@Test
	void nestingThroughMacrosCountsToo() {
		// Eight macros of ten parentheses each: no single expression nests deeply and the macro chain is short,
		// but together the evaluation is eighty levels deep, which is what the call stack would hold.
		Map<String, String> macros = new java.util.HashMap<>();
		for (int i = 0; i < 8; i++) {
			macros.put("M" + i, "(".repeat(10) + "M" + (i + 1) + ")".repeat(10));
		}
		macros.put("M8", "1");
		assertThatThrownBy(() -> test("M0", macros))
			.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("deeply");
		macros.put("M4", "1");
		assertThat(test("M0", macros)).isTrue();
	}

	@Test
	void anExpressionOfAThousandTermsIsFine() {
		assertThat(test("1+".repeat(1000) + "1", Map.of())).isTrue();
	}

	@Test
	void tooLongAnExpressionIsRefused() {
		assertThatThrownBy(() -> test("1+".repeat(5000) + "1", Map.of()))
			.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("too long");
	}

	@Test
	void macrosThatReferenceEachOtherManyTimesAreEvaluatedOnce() {
		// M0 = M1+M1+...+M1 (ten times), M1 = M2+...: without memoizing this is ten to the fifteenth evaluations.
		Map<String, String> macros = new java.util.HashMap<>();
		for (int i = 0; i < 15; i++) {
			macros.put("M" + i, ("M" + (i + 1) + "+").repeat(9) + "M" + (i + 1));
		}
		macros.put("M15", "1");
		org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(5),
			() -> assertThat(test("M0", macros)).isTrue());
	}

	@Test
	void aBudgetOfStepsStopsExpressionsThatAreCheapToWriteAndCostlyToRun() {
		Map<String, String> macros = new java.util.HashMap<>();
		StringBuilder sum = new StringBuilder("0");
		for (int i = 0; i < 60; i++) {
			macros.put("M" + i, "1+".repeat(1999) + "1");
			sum.append("+M").append(i);
		}
		assertThatThrownBy(() -> test(sum.toString(), macros))
			.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("too complex");
	}

	@Test
	void aMacroThatPointsAtItselfIsRefused() {
		assertThatThrownBy(() -> test("A", Map.of("A", "B", "B", "A"))).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void floatLiteralsAreNotSupportedAndSaySo() {
		assertThatThrownBy(() -> test("0.10 > 0", Map.of())).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void rejectsBadExpressions() {
		assertThatThrownBy(() -> test("(1", Map.of())).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> test("1 +", Map.of())).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> test("1 / 0", Map.of())).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> test("1 $ 2", Map.of())).isInstanceOf(IllegalArgumentException.class);
	}
}
