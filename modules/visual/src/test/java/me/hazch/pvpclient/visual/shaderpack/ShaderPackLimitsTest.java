package me.hazch.pvpclient.visual.shaderpack;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** A pack from the internet may list far more than any real one does; what is read and kept has a ceiling. */
class ShaderPackLimitsTest {

	@Test
	void programFilesBeyondTheCeilingAreLeftUnreadWithOneNote() {
		int count = ShaderPack.MAX_PROGRAM_FILES + 100;
		String[] entries = new String[count * 2];
		for (int i = 0; i < count; i++) {
			entries[i * 2] = String.format("shaders/p%05d.fsh", i);
			entries[i * 2 + 1] = "void main() {}\n";
		}
		ShaderPack pack = ShaderPack.load(MemoryPack.of(entries));
		assertThat(pack.problems()).anyMatch(problem -> problem.contains("only the first " + ShaderPack.MAX_PROGRAM_FILES));
	}

	@Test
	void optionsBeyondTheCeilingAreDropped() {
		StringBuilder text = new StringBuilder("#version 120\n");
		for (int i = 0; i < ShaderPack.MAX_OPTIONS + 500; i++) {
			text.append("#define OPT").append(i).append(" 1 // [1 2]\n");
		}
		ShaderPack pack = ShaderPack.load(MemoryPack.of("shaders/final.fsh", text.toString(), "shaders/final.vsh", "void main() {}\n"));
		assertThat(pack.options()).hasSize(ShaderPack.MAX_OPTIONS);
		assertThat(pack.problems()).anyMatch(problem -> problem.contains("options"));
	}

	@Test
	void anOrdinaryPackHasNoProblems() {
		ShaderPack pack = ShaderPack.load(MemoryPack.of("shaders/final.fsh", "void main() {}\n", "shaders/final.vsh", "void main() {}\n"));
		assertThat(pack.problems()).isEmpty();
	}
}
