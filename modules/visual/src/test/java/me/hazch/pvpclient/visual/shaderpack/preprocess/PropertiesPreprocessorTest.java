package me.hazch.pvpclient.visual.shaderpack.preprocess;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import me.hazch.pvpclient.visual.shaderpack.source.PackException;
import org.junit.jupiter.api.Test;

class PropertiesPreprocessorTest {

	private static String run(String text, Map<String, String> macros) {
		return PropertiesPreprocessor.process(text, macros);
	}

	@Test
	void plainLinesPassThrough() {
		assertThat(run("clouds=off\nsun=false\n", Map.of())).isEqualTo("clouds=off\nsun=false\n");
	}

	@Test
	void commentsAreDropped() {
		assertThat(run("# a comment\nsun=false\n", Map.of())).isEqualTo("sun=false\n");
	}

	@Test
	void ifdefKeepsTheBranchWhenTheMacroIsDefined() {
		String text = "#ifdef SHADOWS\nshadowTerrain=true\n#else\nshadowTerrain=false\n#endif\n";
		assertThat(run(text, Map.of("SHADOWS", ""))).isEqualTo("shadowTerrain=true\n");
		assertThat(run(text, Map.of())).isEqualTo("shadowTerrain=false\n");
	}

	@Test
	void ifndefIsTheOpposite() {
		String text = "#ifndef SHADOWS\nx=1\n#endif\n";
		assertThat(run(text, Map.of())).isEqualTo("x=1\n");
		assertThat(run(text, Map.of("SHADOWS", ""))).isEmpty();
	}

	@Test
	void ifUsesAnExpressionAndElifPicksTheFirstTrueBranch() {
		String text = "#if QUALITY == 1\nq=low\n#elif QUALITY == 2\nq=high\n#else\nq=other\n#endif\n";
		assertThat(run(text, Map.of("QUALITY", "1"))).isEqualTo("q=low\n");
		assertThat(run(text, Map.of("QUALITY", "2"))).isEqualTo("q=high\n");
		assertThat(run(text, Map.of("QUALITY", "9"))).isEqualTo("q=other\n");
	}

	@Test
	void onlyOneBranchRunsEvenWhenSeveralAreTrue() {
		String text = "#if 1\na=1\n#elif 1\na=2\n#else\na=3\n#endif\n";
		assertThat(run(text, Map.of())).isEqualTo("a=1\n");
	}

	@Test
	void branchesNest() {
		String text = "#ifdef A\n#ifdef B\nboth=1\n#else\nonlyA=1\n#endif\n#endif\n";
		assertThat(run(text, Map.of("A", "", "B", ""))).isEqualTo("both=1\n");
		assertThat(run(text, Map.of("A", ""))).isEqualTo("onlyA=1\n");
		assertThat(run(text, Map.of("B", ""))).isEmpty();
	}

	@Test
	void defineAndUndefChangeLaterConditions() {
		String text = "#define FANCY\n#ifdef FANCY\nclouds=fancy\n#endif\n#undef FANCY\n#ifdef FANCY\nclouds=none\n#endif\n";
		assertThat(run(text, Map.of())).isEqualTo("clouds=fancy\n");
	}

	@Test
	void definesInsideAnInactiveBranchDoNothing() {
		String text = "#ifdef NOPE\n#define LATER\n#endif\n#ifdef LATER\nx=1\n#endif\n";
		assertThat(run(text, Map.of())).isEmpty();
	}

	@Test
	void doesNotModifyTheCallersMacros() {
		Map<String, String> macros = new java.util.HashMap<>();
		run("#define NEW 1\n", macros);
		assertThat(macros).isEmpty();
	}

	@Test
	void reportsUnbalancedDirectivesWithALineNumber() {
		assertThatThrownBy(() -> run("a=1\n#endif\n", Map.of()))
			.isInstanceOf(PackException.class).hasMessageContaining("line 2");
		assertThatThrownBy(() -> run("#ifdef A\na=1\n", Map.of()))
			.isInstanceOf(PackException.class).hasMessageContaining("#endif");
		assertThatThrownBy(() -> run("#else\n", Map.of()))
			.isInstanceOf(PackException.class).hasMessageContaining("line 1");
	}

	@Test
	void aHashFollowedByASpaceIsAlwaysProse() {
		String text = "# if you enable this, shadows get darker\n# define X below\n#ifdef X\na=1\n#endif\n";
		assertThat(run(text, Map.of())).isEmpty();
		assertThat(run("# else we are done\nb=1\n", Map.of())).isEqualTo("b=1\n");
	}

	@Test
	void aWordThatMerelyStartsLikeADirectiveIsAComment() {
		assertThat(run("#iffy business\n#defined behaviour\nb=1\n", Map.of())).isEqualTo("b=1\n");
	}

	@Test
	void aTolerantRunTreatsABadConditionAsFalseAndListsIt() {
		java.util.List<String> problems = new java.util.ArrayList<>();
		String text = "#if 1.5 > 1\na=1\n#else\na=2\n#endif\n";
		assertThat(PropertiesPreprocessor.process(text, Map.of(), problems)).isEqualTo("a=2\n");
		assertThat(problems).hasSize(1);
		assertThat(problems.get(0)).contains("line 1");
	}

	@Test
	void aTolerantRunDoesNotEvaluateConditionsOfBranchesThatAreOff() {
		java.util.List<String> problems = new java.util.ArrayList<>();
		PropertiesPreprocessor.process("#if 0\n#if 1.5 > 1\n#endif\n#elif 0\n#endif\n", Map.of(), problems);
		assertThat(problems).isEmpty();
	}

	@Test
	void aTolerantRunStillRejectsUnbalancedDirectives() {
		assertThatThrownBy(() -> PropertiesPreprocessor.process("#endif\n", Map.of(), new java.util.ArrayList<>()))
			.isInstanceOf(PackException.class);
	}

	@Test
	void reportsABadConditionWithALineNumber() {
		assertThatThrownBy(() -> run("a=1\n#if (1\nb=1\n#endif\n", Map.of()))
			.isInstanceOf(PackException.class).hasMessageContaining("line 2");
	}
}
