package me.hazch.pvpclient.visual.shaderpack.pipeline;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import me.hazch.pvpclient.visual.shaderpack.source.PackText;

/**
 * How a pack wants its colour buffers made, from the {@code const} lines it writes in its programs (often inside a block comment
 * so the compiler never sees them): {@code colortexNFormat}, {@code colortexNClear}, {@code colortexNClearColor} and
 * {@code colortexNMipmapEnabled}, where the buffer may also be called by its old name ({@code gaux1}...). A buffer the pack says
 * nothing about is RGBA8, cleared every frame and without mipmaps.
 *
 * <p>The sources are the programs' own text, so one buffer may be declared by several; the first declaration wins.
 */
public final class BufferSettings {

	public static final int COUNT = DrawBuffers.MAX_TARGETS;

	/** Longest value read: a declaration is a few words; a hostile file could make a line of megabytes. */
	private static final int MAX_VALUE_CHARS = 120;
	/** Possessive throughout: the text is a downloaded pack's, and gaps that can hand characters back to the value take quadratic time. */
	private static final Pattern DECLARATION = Pattern.compile(
		"^[ \\t]*+(?:/\\*++[ \\t]*+)?(?:const[ \\t]++)?(int|bool|vec4)[ \\t]++([A-Za-z0-9_]{1,40}+)[ \\t]*+=[ \\t]*+([^;\\r\\n]{1,"
			+ MAX_VALUE_CHARS + "}+);", Pattern.MULTILINE);
	private static final Pattern BUFFER_SETTING =
		Pattern.compile("(colortex\\d{1,2}|gcolor|gdepth|gnormal|composite|gaux[1-4])(Format|ClearColor|Clear|MipmapEnabled)");
	private static final Pattern FLOAT = Pattern.compile("[-+]?[0-9]*\\.?[0-9]+(?:[eE][-+]?[0-9]+)?[fF]?");

	private final BufferFormat[] formats = new BufferFormat[COUNT];
	private final boolean[] clears = new boolean[COUNT];
	private final float[][] clearColors = new float[COUNT][];
	private final boolean[] mipmaps = new boolean[COUNT];
	private final List<String> problems = new ArrayList<>();

	private BufferSettings() {
		Arrays.fill(formats, BufferFormat.RGBA8);
		Arrays.fill(clears, true);
	}

	/** What a pack that says nothing gets. */
	public static BufferSettings defaults() {
		return new BufferSettings();
	}

	/** Reads the declarations of every one of {@code sources}, in order; the first to declare a setting of a buffer wins. */
	public static BufferSettings parse(Iterable<String> sources) {
		BufferSettings settings = new BufferSettings();
		Set<String> seen = new HashSet<>();
		for (String source : sources) {
			Matcher matcher = DECLARATION.matcher(source);
			while (matcher.find()) {
				settings.read(matcher.group(1), matcher.group(2), matcher.group(3).strip(), seen);
			}
		}
		return settings;
	}

	public BufferFormat format(int buffer) {
		return formats[buffer];
	}

	/** Whether the buffer starts every frame cleared. When false it keeps what the last frame left in it. */
	public boolean clears(int buffer) {
		return clears[buffer];
	}

	/** The colour the buffer is cleared to when the pack names one. */
	public Optional<float[]> clearColor(int buffer) {
		return Optional.ofNullable(clearColors[buffer]).map(float[]::clone);
	}

	public boolean mipmaps(int buffer) {
		return mipmaps[buffer];
	}

	public List<String> problems() {
		return List.copyOf(problems);
	}

	private void read(String type, String name, String value, Set<String> seen) {
		Matcher setting = BUFFER_SETTING.matcher(name);
		if (!setting.matches()) {
			return;
		}
		int buffer = bufferNumber(setting.group(1));
		String kind = setting.group(2);
		if (buffer < 0 || buffer >= COUNT || !seen.add(buffer + kind)) {
			return;
		}
		switch (kind) {
			case "Format" -> {
				if (type.equals("int")) {
					readFormat(name, buffer, value);
				}
			}
			case "Clear" -> {
				if (type.equals("bool")) {
					readClear(name, buffer, value);
				}
			}
			case "MipmapEnabled" -> {
				if (type.equals("bool")) {
					readMipmap(name, buffer, value);
				}
			}
			case "ClearColor" -> {
				if (type.equals("vec4")) {
					readClearColor(name, buffer, value);
				}
			}
			default -> {
			}
		}
	}

	private void readFormat(String name, int buffer, String value) {
		Optional<BufferFormat> format = BufferFormat.named(value);
		if (format.isPresent()) {
			formats[buffer] = format.get();
		} else {
			PackText.addProblem(problems, name + ": " + value + " is not a format this renderer can use for a colour buffer; RGBA8 is used");
		}
	}

	private void readClear(String name, int buffer, String value) {
		Boolean parsed = bool(value);
		if (parsed == null) {
			PackText.addProblem(problems, name + ": '" + value + "' is not true or false");
		} else {
			clears[buffer] = parsed;
		}
	}

	private void readMipmap(String name, int buffer, String value) {
		Boolean parsed = bool(value);
		if (parsed == null) {
			PackText.addProblem(problems, name + ": '" + value + "' is not true or false");
		} else {
			mipmaps[buffer] = parsed;
		}
	}

	private void readClearColor(String name, int buffer, String value) {
		float[] color = vec4(value);
		if (color == null) {
			PackText.addProblem(problems, name + ": '" + value + "' is not a vec4 of numbers");
		} else {
			clearColors[buffer] = color;
		}
	}

	private static Boolean bool(String value) {
		return switch (value) {
			case "true" -> Boolean.TRUE;
			case "false" -> Boolean.FALSE;
			default -> null;
		};
	}

	/** {@code vec4(a, b, c, d)} or {@code vec4(a)}; null if it is anything else. */
	private static float[] vec4(String value) {
		if (!value.startsWith("vec4(") || !value.endsWith(")")) {
			return null;
		}
		String[] parts = value.substring("vec4(".length(), value.length() - 1).split(",", -1);
		if (parts.length != 1 && parts.length != 4) {
			return null;
		}
		float[] numbers = new float[4];
		for (int i = 0; i < parts.length; i++) {
			String part = parts[i].strip();
			if (!FLOAT.matcher(part).matches()) {
				return null;
			}
			numbers[i] = Float.parseFloat(part);
		}
		if (parts.length == 1) {
			Arrays.fill(numbers, numbers[0]);
		}
		return numbers;
	}

	/** The number of a buffer written {@code colortex3} or by its old name; -1 for a name that is not a buffer. */
	private static int bufferNumber(String name) {
		Map<String, Integer> legacy = Map.of("gcolor", 0, "gdepth", 1, "gnormal", 2, "composite", 3,
			"gaux1", 4, "gaux2", 5, "gaux3", 6, "gaux4", 7);
		Integer old = legacy.get(name);
		if (old != null) {
			return old;
		}
		return Integer.parseInt(name.substring("colortex".length()));
	}
}
