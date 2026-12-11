package me.hazch.pvpclient.shader.buffer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import me.hazch.pvpclient.shader.program.ActiveSource;

/**
 * Which colour buffers a fragment shader writes, in the order of its {@code gl_FragData} entries, from a block comment
 * reading {@code DRAWBUFFERS:0257} (digits, buffers 0 to 9) or {@code RENDERTARGETS: 0,2,5,7} (comma separated).
 * Without either the shader writes the first eight.
 *
 * @param targets     the buffers written, each once, in the order the shader lists them
 * @param slots       one entry per {@code gl_FragData} index the shader declared: the buffer it goes to, or
 *                    {@link #SKIPPED} for an entry that is ignored (beyond {@link #MAX_TARGETS}, or named twice), so that
 *                    the entries after it still line up with the shader's {@code gl_FragData} numbers
 * @param unsupported buffers named but beyond {@link #MAX_TARGETS}, or named twice, which are ignored
 * @param declared    whether the shader said so itself
 */
public record DrawBuffers(List<Integer> targets, List<Integer> slots, List<Integer> unsupported, boolean declared) {

	/** Buffers a program can write at once (and the number this renderer allocates). */
	public static final int MAX_TARGETS = 8;

	/** The slot of a listed buffer that cannot be written. */
	public static final int SKIPPED = -1;

	/** What a shader without a declaration writes. */
	public static final DrawBuffers DEFAULT =
		new DrawBuffers(List.of(0, 1, 2, 3, 4, 5, 6, 7), List.of(0, 1, 2, 3, 4, 5, 6, 7), List.of(), false);

	/**
	 * These two read text from downloaded packs, so each is written so that a long run of spaces cannot be matched in
	 * more than one way (the list of numbers is bounded and not followed by spaces of its own): the time stays linear.
	 */
	private static final int MAX_LIST_CHARS = 200;
	private static final Pattern DRAW_BUFFERS = Pattern.compile("/\\*\\s*DRAWBUFFERS\\s*:\\s*(\\d{1,64})\\s*\\*/");
	private static final Pattern RENDER_TARGETS =
		Pattern.compile("/\\*\\s*RENDERTARGETS\\s*:([\\d,\\s]{0," + MAX_LIST_CHARS + "})\\*/");

	public DrawBuffers {
		targets = List.copyOf(targets);
		slots = List.copyOf(slots);
		unsupported = List.copyOf(unsupported);
	}

	/** Reads the declaration of {@code fragmentSource} as it is under {@code macros}. */
	public static DrawBuffers parse(String fragmentSource, Map<String, String> macros) {
		String active = ActiveSource.of(fragmentSource, macros);
		Optional<List<Integer>> listed = renderTargets(active).or(() -> drawBuffers(active));
		if (listed.isEmpty()) {
			return DEFAULT;
		}
		List<Integer> targets = new ArrayList<>();
		List<Integer> slots = new ArrayList<>();
		List<Integer> unsupported = new ArrayList<>();
		for (int buffer : listed.get()) {
			boolean usable = buffer < MAX_TARGETS && !targets.contains(buffer);
			(usable ? targets : unsupported).add(buffer);
			slots.add(usable ? buffer : SKIPPED);
		}
		return new DrawBuffers(targets, slots, unsupported, true);
	}

	/**
	 * For a program that draws vanilla geometry. A shader without a declaration writes the first eight in OptiFine, but one that
	 * only ever writes {@code gl_FragData[0]} (or {@code gl_FragColor}) leaves the others undefined, and whatever it leaves there
	 * would be written over the data of the other buffers: such a shader gets only the outputs its code uses.
	 */
	public static DrawBuffers parseGeometry(String fragmentSource, Map<String, String> macros) {
		DrawBuffers parsed = parse(fragmentSource, macros);
		if (parsed.declared()) {
			return parsed;
		}
		int highest = Math.min(FragmentOutputs.highestWritten(ActiveSource.of(fragmentSource, macros)), MAX_TARGETS - 1);
		List<Integer> buffers = IntStream.rangeClosed(0, highest).boxed().toList();
		return new DrawBuffers(buffers, buffers, List.of(), false);
	}

	private static Optional<List<Integer>> drawBuffers(String source) {
		Matcher matcher = DRAW_BUFFERS.matcher(source);
		if (!matcher.find()) {
			return Optional.empty();
		}
		return Optional.of(matcher.group(1).chars().map(digit -> digit - '0').boxed().toList());
	}

	private static Optional<List<Integer>> renderTargets(String source) {
		Matcher matcher = RENDER_TARGETS.matcher(source);
		if (!matcher.find()) {
			return Optional.empty();
		}
		List<Integer> buffers = new ArrayList<>();
		for (String item : matcher.group(1).strip().split("[,\\s]+")) {
			if (!item.isEmpty() && item.length() <= 2) {
				buffers.add(Integer.parseInt(item));
			}
		}
		return Optional.of(buffers);
	}
}
