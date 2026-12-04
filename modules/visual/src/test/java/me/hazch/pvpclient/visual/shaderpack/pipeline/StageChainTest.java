package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import me.hazch.pvpclient.visual.shaderpack.MemoryPack;
import me.hazch.pvpclient.visual.shaderpack.ShaderPack;
import me.hazch.pvpclient.visual.shaderpack.option.OptionValues;
import me.hazch.pvpclient.visual.shaderpack.pipeline.Stage.Phase;
import org.junit.jupiter.api.Test;

class StageChainTest {

	private static final String BODY = "void main() {}\n";

	private static StageChain plan(String properties, String... programs) {
		String[] entries = new String[programs.length * 2 + 2];
		for (int i = 0; i < programs.length; i++) {
			entries[i * 2] = "shaders/" + programs[i];
			entries[i * 2 + 1] = BODY;
		}
		entries[entries.length - 2] = "shaders/shaders.properties";
		entries[entries.length - 1] = properties;
		ShaderPack pack = ShaderPack.load(MemoryPack.of(entries));
		return StageChain.plan(pack, pack.properties(OptionValues.empty()));
	}

	private static java.util.List<String> names(StageChain chain) {
		return chain.stages().stream().map(Stage::program).toList();
	}

	@Test
	void stagesRunInTheOrderPrepareDeferredCompositeFinal() {
		StageChain chain = plan("", "final.vsh", "final.fsh", "composite.vsh", "composite.fsh", "deferred.vsh", "deferred.fsh",
			"prepare.vsh", "prepare.fsh");
		assertThat(names(chain)).containsExactly("prepare", "deferred", "composite", "final");
		assertThat(chain.problems()).isEmpty();
	}

	@Test
	void numberedProgramsRunInNumericOrderNotAlphabetical() {
		StageChain chain = plan("",
			"composite10.vsh", "composite10.fsh", "composite2.vsh", "composite2.fsh", "composite.vsh", "composite.fsh",
			"composite1.vsh", "composite1.fsh", "composite99.vsh", "composite99.fsh");
		assertThat(names(chain)).containsExactly("composite", "composite1", "composite2", "composite10", "composite99");
	}

	@Test
	void gapsInTheNumberingAreFine() {
		StageChain chain = plan("", "composite.vsh", "composite.fsh", "composite4.vsh", "composite4.fsh");
		assertThat(names(chain)).containsExactly("composite", "composite4");
	}

	@Test
	void programsThatAreNotFullScreenStagesAreIgnored() {
		StageChain chain = plan("", "gbuffers_terrain.vsh", "gbuffers_terrain.fsh", "shadow.vsh", "shadow.fsh",
			"composite0.vsh", "composite0.fsh", "composite100.vsh", "composite100.fsh", "compositeX.vsh", "compositeX.fsh");
		assertThat(chain.stages()).isEmpty();
		assertThat(chain.problems()).isEmpty();
	}

	@Test
	void aProgramNeedsBothItsVertexAndItsFragmentShader() {
		StageChain chain = plan("", "composite.fsh", "composite1.vsh", "composite1.fsh");
		assertThat(names(chain)).containsExactly("composite1");
		assertThat(chain.problems()).hasSize(1);
		assertThat(chain.problems().get(0)).contains("composite").contains(".vsh");
	}

	@Test
	void aProgramSwitchedOffByThePackIsLeftOut() {
		StageChain chain = plan("program.composite1.enabled=false\n",
			"composite.vsh", "composite.fsh", "composite1.vsh", "composite1.fsh");
		assertThat(names(chain)).containsExactly("composite");
		assertThat(chain.problems()).isEmpty();
	}

	@Test
	void stagesCanBeSelectedByPhase() {
		StageChain chain = plan("", "prepare.vsh", "prepare.fsh", "composite.vsh", "composite.fsh", "final.vsh", "final.fsh");
		assertThat(chain.of(Phase.COMPOSITE, Phase.FINAL)).extracting(Stage::program).containsExactly("composite", "final");
		assertThat(chain.of(Phase.DEFERRED)).isEmpty();
		assertThat(chain.hasFinal()).isTrue();
	}

	@Test
	void aPackWithoutFinalSaysSo() {
		StageChain chain = plan("", "composite.vsh", "composite.fsh");
		assertThat(chain.hasFinal()).isFalse();
	}
}
