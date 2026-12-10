package me.hazch.pvpclient.shader.program;

import java.util.ArrayList;
import java.util.Map;
import me.hazch.pvpclient.shader.preprocess.PropertiesPreprocessor;
import me.hazch.pvpclient.shader.source.PackException;

/**
 * The part of a shader source that is not switched off by {@code #if}/{@code #ifdef}, so that a comment such as
 * {@code DRAWBUFFERS} or a {@code const} written for one option choice is not taken from the branch that is off.
 */
public final class ActiveSource {

	private ActiveSource() {
	}

	/**
	 * {@code macros} are the ones defined from outside (Minecraft, GL); the source's own {@code #define}s are followed.
	 * Lines that start with {@code #} are dropped. A condition that cannot be evaluated counts as false, and a source with
	 * unbalanced directives is returned as it is, so a quirk of the pack never hides its declarations altogether.
	 */
	public static String of(String source, Map<String, String> macros) {
		try {
			return PropertiesPreprocessor.process(source, macros, new ArrayList<>());
		} catch (PackException unbalanced) {
			return source;
		}
	}
}
