package me.hazch.pvpclient.visual.shaderpack.pipeline;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import me.hazch.pvpclient.visual.shaderpack.ShaderPack;
import me.hazch.pvpclient.visual.shaderpack.pipeline.Stage.Phase;
import me.hazch.pvpclient.visual.shaderpack.properties.ShaderProperties;

/**
 * The full-screen programs a pack has, in the order they run: {@code prepare}, {@code prepare1}..{@code prepare99},
 * then {@code deferred}, then {@code composite}, and {@code final} last. A program counts only if it has both a vertex
 * and a fragment shader and its {@code program.NAME.enabled} condition holds; the others are listed in
 * {@link #problems()} when they are present but unusable.
 */
public record StageChain(List<Stage> stages, List<String> problems) {

	private static final Pattern NUMBERED = Pattern.compile("(prepare|deferred|composite)([1-9][0-9]?)?");
	private static final String FINAL = "final";
	/** Each pass is compiled on the render thread; real packs have a dozen at most. */
	static final int MAX_STAGES = 32;

	public StageChain {
		stages = List.copyOf(stages);
		problems = List.copyOf(problems);
	}

	public static StageChain plan(ShaderPack pack, ShaderProperties properties) {
		List<Stage> stages = new ArrayList<>();
		List<String> problems = new ArrayList<>();
		for (String program : pack.programs()) {
			Stage stage = stageOf(program);
			if (stage == null || !properties.programEnabled(program)) {
				continue;
			}
			List<String> files = pack.filesOf(program);
			if (files.contains(program + ".vsh") && files.contains(program + ".fsh")) {
				stages.add(stage);
			} else {
				problems.add(program + " is skipped: it needs both a .vsh and a .fsh file");
			}
		}
		stages.sort(Comparator.comparing(Stage::phase).thenComparingInt(Stage::index));
		if (stages.size() > MAX_STAGES) {
			problems.add("The pack has " + stages.size() + " full-screen passes; only " + MAX_STAGES + " are run");
			List<Stage> kept = new ArrayList<>(stages.subList(0, MAX_STAGES - 1));
			kept.add(stages.get(stages.size() - 1));
			return new StageChain(kept, problems);
		}
		return new StageChain(stages, problems);
	}

	/** The stages of the given phases, in running order. */
	public List<Stage> of(Phase... phases) {
		List<Phase> wanted = List.of(phases);
		return stages.stream().filter(stage -> wanted.contains(stage.phase())).toList();
	}

	/** Whether the pack provides its own {@code final} program; if not, colortex0 is shown as it is. */
	public boolean hasFinal() {
		return stages.stream().anyMatch(stage -> stage.phase() == Phase.FINAL);
	}

	private static Stage stageOf(String program) {
		if (program.equals(FINAL)) {
			return new Stage(Phase.FINAL, 0, program);
		}
		Matcher matcher = NUMBERED.matcher(program);
		if (!matcher.matches()) {
			return null;
		}
		Phase phase = Phase.valueOf(matcher.group(1).toUpperCase(java.util.Locale.ROOT));
		int index = matcher.group(2) == null ? 0 : Integer.parseInt(matcher.group(2));
		return new Stage(phase, index, program);
	}
}
