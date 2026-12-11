package me.hazch.pvpclient.shader.program;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import me.hazch.pvpclient.shader.ShaderPack;
import me.hazch.pvpclient.shader.buffer.BufferSettings;
import me.hazch.pvpclient.shader.option.OptionValues;
import me.hazch.pvpclient.shader.source.PackText;

/**
 * The text of every program of a pack, with the options applied and the branches that are switched off left out, which is where
 * a pack writes the {@code const} lines the renderer reads ({@link BufferSettings}, {@link PackConstants}).
 *
 * @param sources  one text per vertex or fragment file
 * @param problems the files that could not be read, one message each
 */
public record ProgramSources(List<String> sources, List<String> problems) {

	/**
	 * How much text is read in all. A zip is cheap to fill with files that each include one large file, so the total is bounded
	 * as well as each one; a pack with more than this is read as far as it goes and the rest is left out.
	 */
	static final int MAX_TOTAL_CHARS = 8_000_000;

	public ProgramSources {
		sources = List.copyOf(sources);
		problems = List.copyOf(problems);
	}

	public static ProgramSources read(ShaderPack pack, OptionValues values, Map<String, String> macros) {
		List<String> sources = new ArrayList<>();
		List<String> problems = new ArrayList<>();
		long total = 0;
		for (String program : pack.programs()) {
			for (String file : pack.filesOf(program)) {
				if (!file.endsWith(".fsh") && !file.endsWith(".vsh")) {
					continue;
				}
				if (total > MAX_TOTAL_CHARS) {
					PackText.addProblem(problems, "The programs of the pack are longer than " + MAX_TOTAL_CHARS
						+ " characters in all: the rest are not read for its settings");
					return new ProgramSources(sources, problems);
				}
				try {
					String source = ActiveSource.of(pack.source(file, values), macros);
					total += source.length();
					sources.add(source);
				} catch (RuntimeException e) {
					PackText.addProblem(problems, file + " could not be read for the pack's settings");
				}
			}
		}
		return new ProgramSources(sources, problems);
	}
}
