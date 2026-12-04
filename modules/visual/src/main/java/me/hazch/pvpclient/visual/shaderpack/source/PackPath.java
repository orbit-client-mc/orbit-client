package me.hazch.pvpclient.visual.shaderpack.source;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Paths inside a shader pack: always relative, forward slashes, and never pointing outside the pack. Names that
 * Windows would treat specially (reserved devices, trailing dots or spaces, characters it forbids) are refused on every
 * system, so a folder pack and a zip pack behave alike.
 */
public final class PackPath {

	/** The folder that holds a pack's programs. */
	public static final String SHADERS = "shaders";

	private static final String FORBIDDEN_CHARACTERS = "<>\"|?*";
	private static final Set<String> RESERVED_NAMES = Set.of(
		"con", "prn", "aux", "nul",
		"com1", "com2", "com3", "com4", "com5", "com6", "com7", "com8", "com9",
		"lpt1", "lpt2", "lpt3", "lpt4", "lpt5", "lpt6", "lpt7", "lpt8", "lpt9",
		// Windows also reserves these with a superscript digit.
		"com¹", "com²", "com³", "lpt¹", "lpt²", "lpt³");

	private PackPath() {
	}

	/** The cleaned-up path, or empty if it is empty, absolute, a drive path, climbs out of the pack or has an unsafe name. */
	public static Optional<String> normalize(String path) {
		if (path == null) {
			return Optional.empty();
		}
		String slashed = path.replace('\\', '/');
		if (slashed.startsWith("/") || slashed.indexOf(':') >= 0) {
			return Optional.empty();
		}
		Deque<String> parts = new ArrayDeque<>();
		for (String part : slashed.split("/")) {
			if (part.isEmpty() || part.equals(".")) {
				continue;
			}
			if (part.equals("..")) {
				if (parts.isEmpty()) {
					return Optional.empty();
				}
				parts.removeLast();
			} else if (isSafeName(part)) {
				parts.addLast(part);
			} else {
				return Optional.empty();
			}
		}
		return parts.isEmpty() ? Optional.empty() : Optional.of(String.join("/", parts));
	}

	/**
	 * Where {@code #include "include"} written in {@code includingFile} points: a leading slash starts at the shaders
	 * folder, anything else at the folder of the including file.
	 */
	public static Optional<String> resolveInclude(String includingFile, String include) {
		if (include == null) {
			return Optional.empty();
		}
		String slashed = include.replace('\\', '/');
		if (slashed.startsWith("/")) {
			return normalize(SHADERS + slashed);
		}
		int lastSlash = includingFile.lastIndexOf('/');
		String folder = lastSlash < 0 ? "" : includingFile.substring(0, lastSlash + 1);
		return normalize(folder + slashed);
	}

	private static boolean isSafeName(String name) {
		if (name.endsWith(" ") || name.endsWith(".")) {
			return false;
		}
		for (int i = 0; i < name.length(); i++) {
			char c = name.charAt(i);
			if (c < ' ' || FORBIDDEN_CHARACTERS.indexOf(c) >= 0) {
				return false;
			}
		}
		int dot = name.indexOf('.');
		String stem = (dot < 0 ? name : name.substring(0, dot)).toLowerCase(Locale.ROOT);
		return !RESERVED_NAMES.contains(stem);
	}
}
