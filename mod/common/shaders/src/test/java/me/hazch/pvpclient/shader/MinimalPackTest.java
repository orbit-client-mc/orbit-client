package me.hazch.pvpclient.shader;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import me.hazch.pvpclient.shader.ShaderPack;
import me.hazch.pvpclient.shader.buffer.DrawBuffers;
import me.hazch.pvpclient.shader.buffer.PingPong;
import me.hazch.pvpclient.shader.option.OptionValues;
import me.hazch.pvpclient.shader.option.ShaderOption;
import me.hazch.pvpclient.shader.preprocess.StandardMacros;
import me.hazch.pvpclient.shader.program.GlMacros;
import me.hazch.pvpclient.shader.program.SourceFinalizer;
import me.hazch.pvpclient.shader.program.Stage;
import me.hazch.pvpclient.shader.program.Stage.Phase;
import me.hazch.pvpclient.shader.program.StageChain;
import me.hazch.pvpclient.shader.property.ShaderProperties;
import me.hazch.pvpclient.shader.source.DirectoryPackSource;
import org.junit.jupiter.api.Test;

/** The minimal pack in {@code src/test/resources/shaderpacks/minimal}, read from disk like a real pack. */
class MinimalPackTest {

	static Path packFolder() throws URISyntaxException {
		return Path.of(Objects.requireNonNull(MinimalPackTest.class.getResource("/shaderpacks/minimal")).toURI());
	}

	private static ShaderPack load() throws Exception {
		return ShaderPack.load(new DirectoryPackSource(packFolder()));
	}

	@Test
	void theChainIsTwoCompositesAndAFinal() throws Exception {
		try (ShaderPack pack = load()) {
			ShaderProperties properties = pack.properties(OptionValues.empty());
			StageChain chain = StageChain.plan(pack, properties);
			assertThat(chain.stages()).extracting(Stage::program).containsExactly("composite", "composite1", "final");
			assertThat(chain.problems()).isEmpty();
			assertThat(pack.problems()).isEmpty();
			assertThat(properties.problems()).isEmpty();
			assertThat(chain.of(Phase.COMPOSITE)).hasSize(2);
		}
	}

	@Test
	void theOptionsOfBothCompositesAreFound() throws Exception {
		try (ShaderPack pack = load()) {
			assertThat(pack.options()).extracting(ShaderOption::name)
				.containsExactlyInAnyOrder("TINT", "TINT_STRENGTH", "GLOW", "HAZE", "VIGNETTE", "VIGNETTE_STRENGTH");
		}
	}

	@Test
	void whatEachPassWritesIsReadFromItsSource() throws Exception {
		try (ShaderPack pack = load()) {
			OptionValues values = OptionValues.empty();
			assertThat(DrawBuffers.parse(pack.source("composite.fsh", values), Map.of()).targets()).containsExactly(0, 1);
			assertThat(DrawBuffers.parse(pack.source("composite1.fsh", values), Map.of()).targets()).containsExactly(0);
			assertThat(DrawBuffers.parse(pack.source("final.fsh", values), Map.of())).isEqualTo(DrawBuffers.DEFAULT);
		}
	}

	@Test
	void theSecondPassReadsWhatTheFirstWroteAndFinalReadsWhatTheSecondWrote() throws Exception {
		try (ShaderPack pack = load()) {
			PingPong state = PingPong.INITIAL;
			int firstWrote0 = state.altSlot(0);
			int firstWrote1 = state.altSlot(1);
			state = state.afterPass(List.of(0, 1));
			assertThat(state.mainSlot(0)).isEqualTo(firstWrote0);
			assertThat(state.mainSlot(1)).isEqualTo(firstWrote1);
			int secondWrote0 = state.altSlot(0);
			state = state.afterPass(List.of(0));
			assertThat(state.mainSlot(0)).isEqualTo(secondWrote0);
			assertThat(state.mainSlot(1)).isEqualTo(firstWrote1);
		}
	}

	@Test
	void everyProgramCanBeFinishedForTheDriver() throws Exception {
		Map<String, String> macros = new java.util.HashMap<>(StandardMacros.minecraft("Windows 11"));
		macros.putAll(GlMacros.of("4.6.0 NVIDIA", "4.60 NVIDIA", "NVIDIA Corporation", "NVIDIA GeForce RTX", List.of()));
		try (ShaderPack pack = load()) {
			for (String file : List.of("composite.vsh", "composite.fsh", "composite1.vsh", "composite1.fsh", "final.vsh", "final.fsh")) {
				String finished = SourceFinalizer.finish(pack.source(file, OptionValues.empty()), macros).source();
				assertThat(finished).startsWith("#version 120\n").contains("#define MC_VERSION 10809").contains("#define MC_GL_VERSION 460")
					.doesNotContain("#include");
			}
		}
	}

	@Test
	void switchingAnOptionOffChangesTheSourceTheDriverGets() throws Exception {
		try (ShaderPack pack = load()) {
			String on = pack.source("composite.fsh", OptionValues.empty());
			String off = pack.source("composite.fsh", OptionValues.empty().with("TINT", "false"));
			assertThat(on).contains("\n#define TINT ");
			assertThat(off).contains("// #define TINT ");
		}
	}

	@Test
	void theProfilesOfThePackWork() throws Exception {
		try (ShaderPack pack = load()) {
			ShaderProperties properties = pack.properties(OptionValues.empty());
			assertThat(properties.profiles()).containsOnlyKeys("OFF", "LIGHT");
			assertThat(properties.sliders()).containsExactlyInAnyOrder("TINT_STRENGTH", "VIGNETTE_STRENGTH");
		}
	}
}
