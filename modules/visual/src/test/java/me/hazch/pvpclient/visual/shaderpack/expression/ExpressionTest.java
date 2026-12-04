package me.hazch.pvpclient.visual.shaderpack.expression;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The small expression language of {@code uniform.float.name = ...} lines in {@code shaders.properties}. */
class ExpressionTest {

	private static final Set<String> KNOWN = Set.of("frameCounter", "rainStrength", "biome", "temperature", "x");

	private static double eval(String text, Map<String, Double> variables) {
		Expression expression = Expression.parse(text, KNOWN::contains);
		return expression.eval(new Expression.Context() {
			@Override
			public double variable(String name) {
				return variables.getOrDefault(name, 0.0);
			}

			@Override
			public double smooth(int id, double value, double up, double down) {
				return value;
			}
		});
	}

	private static double eval(String text) {
		return eval(text, Map.of());
	}

	@Test
	void numbersAndArithmeticFollowThePrecedenceOfC() {
		assertThat(eval("1 + 2 * 3")).isEqualTo(7.0);
		assertThat(eval("(1 + 2) * 3")).isEqualTo(9.0);
		assertThat(eval("10 - 4 - 3")).isEqualTo(3.0);
		assertThat(eval("2 * 3 % 4")).isEqualTo(2.0);
		assertThat(eval("-2 + 5")).isEqualTo(3.0);
		assertThat(eval("1.5e1 + .5")).isEqualTo(15.5);
	}

	@Test
	void comparisonsAndLogicGiveOneOrZero() {
		assertThat(eval("1 < 2")).isEqualTo(1.0);
		assertThat(eval("2 <= 1")).isEqualTo(0.0);
		assertThat(eval("3 == 3")).isEqualTo(1.0);
		assertThat(eval("3 != 3")).isEqualTo(0.0);
		assertThat(eval("1 < 2 && 2 < 3")).isEqualTo(1.0);
		assertThat(eval("1 > 2 || 2 > 3")).isEqualTo(0.0);
		assertThat(eval("!0")).isEqualTo(1.0);
		assertThat(eval("!(1 == 1)")).isEqualTo(0.0);
		assertThat(eval("true && !false")).isEqualTo(1.0);
	}

	@Test
	void variablesAreReadFromTheContext() {
		assertThat(eval("rainStrength * 2 + 1", Map.of("rainStrength", 0.5))).isEqualTo(2.0);
		assertThat(eval("fmod(frameCounter, 8)", Map.of("frameCounter", 13.0))).isEqualTo(5.0);
	}

	@Test
	void theFunctionsOfTheFormatWork() {
		assertThat(eval("min(3, 1, 2)")).isEqualTo(1.0);
		assertThat(eval("max(3, 1, 2)")).isEqualTo(3.0);
		assertThat(eval("clamp(5, 0, 1)")).isEqualTo(1.0);
		assertThat(eval("abs(-3)")).isEqualTo(3.0);
		assertThat(eval("floor(2.7) + ceil(2.1)")).isEqualTo(5.0);
		assertThat(eval("sqrt(16)")).isEqualTo(4.0);
		assertThat(eval("pow(2, 10)")).isEqualTo(1024.0);
		assertThat(eval("frac(2.75)")).isCloseTo(0.75, within(1.0E-9));
		assertThat(eval("sin(torad(90))")).isCloseTo(1.0, within(1.0E-9));
		assertThat(eval("todeg(pi)")).isCloseTo(180.0, within(1.0E-9));
		assertThat(eval("signum(-4)")).isEqualTo(-1.0);
		assertThat(eval("round(2.5)")).isEqualTo(3.0);
		assertThat(eval("equals(1.0, 1.0004, 0.001)")).isEqualTo(1.0);
	}

	@Test
	void fmodIsTheFloorModuloSoNegativeNumbersWrapAround() {
		assertThat(eval("fmod(-1, 8)")).isEqualTo(7.0);
		assertThat(eval("fmod(9, 8)")).isEqualTo(1.0);
	}

	@Test
	void ifPicksTheFirstConditionThatHoldsAndElseFallsThrough() {
		assertThat(eval("if(1 > 2, 10, 20)")).isEqualTo(20.0);
		assertThat(eval("if(1 < 2, 10, 20)")).isEqualTo(10.0);
		assertThat(eval("if(x == 1, 10, x == 2, 20, 30)", Map.of("x", 2.0))).isEqualTo(20.0);
		assertThat(eval("if(x == 1, 10, x == 2, 20, 30)", Map.of("x", 3.0))).isEqualTo(30.0);
	}

	@Test
	void inTestsWhetherAValueIsOneOfTheOthers() {
		assertThat(eval("in(biome, 6, 134)", Map.of("biome", 134.0))).isEqualTo(1.0);
		assertThat(eval("in(biome, 6, 134)", Map.of("biome", 1.0))).isEqualTo(0.0);
	}

	@Test
	void biomeNamesAreNumbers() {
		assertThat(eval("in(biome, BIOME_SWAMP, BIOME_SWAMP_HILLS)", Map.of("biome", 6.0))).isEqualTo(1.0);
		assertThat(eval("in(biome, BIOME_SWAMP, BIOME_SWAMP_HILLS)", Map.of("biome", 134.0))).isEqualTo(1.0);
		assertThat(eval("in(biome, BIOME_SWAMP, BIOME_SWAMP_HILLS)", Map.of("biome", 4.0))).isEqualTo(0.0);
	}

	@Test
	void smoothAsksTheContextToSmoothTheValue() {
		Expression expression = Expression.parse("smooth(7, if(x > 0, 1, 0), 5)", KNOWN::contains);
		double[] seen = new double[4];
		double result = expression.eval(new Expression.Context() {
			@Override
			public double variable(String name) {
				return 1.0;
			}

			@Override
			public double smooth(int id, double value, double up, double down) {
				seen[0] = id;
				seen[1] = value;
				seen[2] = up;
				seen[3] = down;
				return 0.25;
			}
		});

		assertThat(result).isEqualTo(0.25);
		assertThat(seen).containsExactly(7.0, 1.0, 5.0, 5.0);
	}

	@Test
	void anUnknownNameOrFunctionIsRejectedWhenReadNotWhenRun() {
		assertThatThrownBy(() -> Expression.parse("nothing + 1", KNOWN::contains)).isInstanceOf(Expression.ParseException.class)
			.hasMessageContaining("nothing");
		assertThatThrownBy(() -> Expression.parse("bogus(1)", KNOWN::contains)).isInstanceOf(Expression.ParseException.class)
			.hasMessageContaining("bogus");
	}

	@Test
	void aWrongNumberOfArgumentsIsRejected() {
		assertThatThrownBy(() -> Expression.parse("sin(1, 2)", KNOWN::contains)).isInstanceOf(Expression.ParseException.class);
		assertThatThrownBy(() -> Expression.parse("fmod(1)", KNOWN::contains)).isInstanceOf(Expression.ParseException.class);
		assertThatThrownBy(() -> Expression.parse("if(1)", KNOWN::contains)).isInstanceOf(Expression.ParseException.class);
	}

	@Test
	void malformedTextIsRejected() {
		for (String text : new String[] {"", "1 +", "(1 + 2", "1 2", "1 + * 2", "min(1,", "$x", "1 ? 2 : 3", "vec3(1.0)"}) {
			assertThatThrownBy(() -> Expression.parse(text, KNOWN::contains)).as(text).isInstanceOf(Expression.ParseException.class);
		}
	}

	@Test
	void aHostileExpressionIsRefusedInsteadOfOverflowingTheStack() {
		String deep = "(".repeat(10_000) + "1" + ")".repeat(10_000);
		assertThatThrownBy(() -> Expression.parse(deep, KNOWN::contains)).isInstanceOf(Expression.ParseException.class);
		String chain = "1" + "+1".repeat(5_000);
		assertThatThrownBy(() -> Expression.parse(chain, KNOWN::contains)).isInstanceOf(Expression.ParseException.class);
		String negations = "-".repeat(10_000) + "1";
		assertThatThrownBy(() -> Expression.parse(negations, KNOWN::contains)).isInstanceOf(Expression.ParseException.class);
	}

	@Test
	void nestingIsBoundedEvenWhenTheTextIsShort() {
		String deep = "(".repeat(900) + "1" + ")".repeat(900);
		assertThatThrownBy(() -> Expression.parse(deep, KNOWN::contains)).isInstanceOf(Expression.ParseException.class)
			.hasMessageContaining("nested");
		String negations = "-".repeat(1_500) + "1";
		assertThatThrownBy(() -> Expression.parse(negations, KNOWN::contains)).isInstanceOf(Expression.ParseException.class)
			.hasMessageContaining("nested");
	}

	@Test
	void aLongButFlatSumStillWorks() {
		String sum = "1" + "+1".repeat(900);
		assertThat(eval(sum)).isEqualTo(901.0);
	}

	@Test
	void divisionByZeroGivesZeroNotInfinityOrNaN() {
		assertThat(eval("1 / 0")).isEqualTo(0.0);
		assertThat(eval("fmod(1, 0)")).isEqualTo(0.0);
		assertThat(eval("sqrt(-1)")).isEqualTo(0.0);
		assertThat(eval("log(0)")).isEqualTo(0.0);
	}

	@Test
	void smoothWithoutAnIdTakesTheValueUpAndDownAndIsNamedByItsPlace() {
		List<double[]> calls = new ArrayList<>();
		Expression.Context context = new Expression.Context() {
			@Override
			public double variable(String name) {
				return 1.0;
			}

			@Override
			public double smooth(int id, double value, double up, double down) {
				calls.add(new double[] {id, value, up, down});
				return 0.0;
			}
		};

		Expression.parse("smooth(if(x > 0, 1, 0), 10, 20) + smooth(x, 3) + smooth(7, x, 5)", KNOWN::contains).eval(context);

		assertThat(calls).hasSize(3);
		assertThat(calls.get(0)).containsExactly(-1.0, 1.0, 10.0, 20.0);
		assertThat(calls.get(1)).containsExactly(-2.0, 1.0, 3.0, 3.0);
		assertThat(calls.get(2)).containsExactly(7.0, 1.0, 5.0, 5.0);
	}

	@Test
	void theIdOfSmoothHasToBeAPlainNumberSoAPackCannotMakeNewOnesEveryFrame() {
		assertThatThrownBy(() -> Expression.parse("smooth(frameCounter, 1, 5, 5)", KNOWN::contains)).isInstanceOf(Expression.ParseException.class)
			.hasMessageContaining("smooth");
		assertThatThrownBy(() -> Expression.parse("smooth(1 + 1, 1, 5, 5)", KNOWN::contains)).isInstanceOf(Expression.ParseException.class);
		assertThatThrownBy(() -> Expression.parse("smooth(1)", KNOWN::contains)).isInstanceOf(Expression.ParseException.class);
		assertThatThrownBy(() -> Expression.parse("smooth(1, 2, 3, 4, 5)", KNOWN::contains)).isInstanceOf(Expression.ParseException.class);
		assertThat(Expression.parse("smooth(3, 1, 5)", KNOWN::contains).eval(new Expression.Context() {
			@Override
			public double variable(String name) {
				return 0.0;
			}

			@Override
			public double smooth(int id, double value, double up, double down) {
				return id;
			}
		})).isEqualTo(3.0);
	}

	@Test
	void smoothIsNeverGivenANotANumberToRememberForEver() {
		double[] seen = new double[1];
		Expression.parse("smooth(1, sqrt(-1), log(0))", KNOWN::contains).eval(new Expression.Context() {
			@Override
			public double variable(String name) {
				return 0.0;
			}

			@Override
			public double smooth(int id, double value, double up, double down) {
				seen[0] = value + up + down;
				return 0.0;
			}
		});

		assertThat(seen[0]).isFinite();
	}
}
