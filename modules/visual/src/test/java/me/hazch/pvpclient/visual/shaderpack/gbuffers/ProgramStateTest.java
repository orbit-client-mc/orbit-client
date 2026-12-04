package me.hazch.pvpclient.visual.shaderpack.gbuffers;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import me.hazch.pvpclient.visual.shaderpack.gbuffers.ProgramState.AlphaTest;
import me.hazch.pvpclient.visual.shaderpack.gbuffers.ProgramState.Blend;
import me.hazch.pvpclient.visual.shaderpack.properties.ShaderProperties;
import org.junit.jupiter.api.Test;

class ProgramStateTest {

	private static final int GL_SRC_ALPHA = 0x0302;
	private static final int GL_ONE_MINUS_SRC_ALPHA = 0x0303;
	private static final int GL_ONE = 1;
	private static final int GL_GREATER = 0x0204;

	@Test
	void blendOffTurnsBlendingOff() {
		assertThat(ProgramState.parseBlend("off")).contains(new Blend(false, 1, 0, 1, 0));
	}

	@Test
	void twoFactorsApplyToColourAndAlphaAlike() {
		assertThat(ProgramState.parseBlend("SRC_ALPHA ONE_MINUS_SRC_ALPHA"))
			.contains(new Blend(true, GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA));
	}

	@Test
	void fourFactorsBlendColourAndAlphaApart() {
		assertThat(ProgramState.parseBlend("SRC_ALPHA ONE_MINUS_SRC_ALPHA ONE ONE_MINUS_SRC_ALPHA"))
			.contains(new Blend(true, GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA));
	}

	@Test
	void blendIgnoresCaseAndExtraSpaces() {
		assertThat(ProgramState.parseBlend("  one   one ")).contains(new Blend(true, GL_ONE, GL_ONE, GL_ONE, GL_ONE));
	}

	@Test
	void aBlendWithAnUnknownFactorOrTheWrongCountIsRejected() {
		assertThat(ProgramState.parseBlend("SRC_ALPHA SOMETHING")).isEmpty();
		assertThat(ProgramState.parseBlend("SRC_ALPHA")).isEmpty();
		assertThat(ProgramState.parseBlend("ONE ONE ONE")).isEmpty();
		assertThat(ProgramState.parseBlend("")).isEmpty();
	}

	@Test
	void alphaTestTakesAFunctionAndAReference() {
		assertThat(ProgramState.parseAlphaTest("GREATER 0.1")).contains(new AlphaTest(true, GL_GREATER, 0.1F));
	}

	@Test
	void alphaTestOffAndFalseTurnTheTestOff() {
		assertThat(ProgramState.parseAlphaTest("off")).contains(new AlphaTest(false, 0x0207, 0.0F));
		assertThat(ProgramState.parseAlphaTest("false")).contains(new AlphaTest(false, 0x0207, 0.0F));
	}

	@Test
	void anAlphaTestWithAnUnknownFunctionOrANonNumberIsRejected() {
		assertThat(ProgramState.parseAlphaTest("BIGGER 0.1")).isEmpty();
		assertThat(ProgramState.parseAlphaTest("GREATER soon")).isEmpty();
		assertThat(ProgramState.parseAlphaTest("GREATER NaN")).isEmpty();
		assertThat(ProgramState.parseAlphaTest("GREATER")).isEmpty();
	}

	@Test
	void theStateOfAProgramComesFromItsOwnKeysOnly() {
		ShaderProperties properties = ShaderProperties.parse("""
			blend.gbuffers_damagedblock=off
			alphaTest.gbuffers_damagedblock=GREATER 0.1
			blend.gbuffers_clouds=ONE ONE
			""", Map.of(), Map.of());
		List<String> problems = new ArrayList<>();

		ProgramState damaged = ProgramState.of(properties, "gbuffers_damagedblock", problems);
		ProgramState other = ProgramState.of(properties, "gbuffers_entities", problems);

		assertThat(damaged.blend()).contains(new Blend(false, 1, 0, 1, 0));
		assertThat(damaged.alphaTest()).contains(new AlphaTest(true, GL_GREATER, 0.1F));
		assertThat(other.isEmpty()).isTrue();
		assertThat(problems).isEmpty();
	}

	@Test
	void aValueThatCannotBeReadIsReportedAndLeftOut() {
		ShaderProperties properties = ShaderProperties.parse("blend.gbuffers_basic=SOMETHING ELSE\n", Map.of(), Map.of());
		List<String> problems = new ArrayList<>();

		ProgramState state = ProgramState.of(properties, "gbuffers_basic", problems);

		assertThat(state.isEmpty()).isTrue();
		assertThat(problems).hasSize(1);
		assertThat(problems.get(0)).contains("blend.gbuffers_basic");
	}
}
