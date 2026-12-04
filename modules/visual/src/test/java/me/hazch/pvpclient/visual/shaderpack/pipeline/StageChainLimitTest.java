package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import me.hazch.pvpclient.visual.shaderpack.MemoryPack;
import me.hazch.pvpclient.visual.shaderpack.ShaderPack;
import me.hazch.pvpclient.visual.shaderpack.option.OptionValues;
import me.hazch.pvpclient.visual.shaderpack.pipeline.Stage.Phase;
import org.junit.jupiter.api.Test;

class StageChainLimitTest {

	private static StageChain planWith(int composites) {
		List<String> entries = new ArrayList<>();
		List<String> programs = new ArrayList<>(List.of("final"));
		programs.add("composite");
		for (int i = 1; i < composites; i++) {
			programs.add("composite" + i);
		}
		for (String program : programs) {
			for (String extension : List.of(".vsh", ".fsh")) {
				entries.add("shaders/" + program + extension);
				entries.add("void main() {}\n");
			}
		}
		ShaderPack pack = ShaderPack.load(MemoryPack.of(entries.toArray(String[]::new)));
		return StageChain.plan(pack, pack.properties(OptionValues.empty()));
	}

	@Test
	void aPackWithTooManyPassesRunsTheFirstOnesAndTheFinal() {
		StageChain chain = planWith(60);
		assertThat(chain.stages()).hasSize(StageChain.MAX_STAGES);
		assertThat(chain.stages().get(chain.stages().size() - 1).phase()).isEqualTo(Phase.FINAL);
		assertThat(chain.stages().get(0).program()).isEqualTo("composite");
		assertThat(chain.problems()).anyMatch(problem -> problem.contains("only " + StageChain.MAX_STAGES + " are run"));
	}

	@Test
	void aPackWithinTheLimitIsUntouched() {
		StageChain chain = planWith(10);
		assertThat(chain.stages()).hasSize(11);
		assertThat(chain.problems()).isEmpty();
	}
}
