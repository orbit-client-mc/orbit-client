package me.hazch.pvpclient.visual.post;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import me.hazch.pvpclient.visual.shaderpack.pipeline.GlMacros;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL32;

/** What the driver says it is: logged once, and turned into the {@code MC_GL_*} macros of shader packs. */
final class GlDiagnostics {

	private static boolean logged;

	private GlDiagnostics() {
	}

	/** One line with the OpenGL version, GLSL version, vendor, renderer and kind of context. */
	static void logOnce(Logger logger) {
		if (logged) {
			return;
		}
		logged = true;
		logger.info("OpenGL {} | GLSL {} | {} | {} | {} context", GL11.glGetString(GL11.GL_VERSION),
			GL11.glGetString(GL20.GL_SHADING_LANGUAGE_VERSION), GL11.glGetString(GL11.GL_VENDOR),
			GL11.glGetString(GL11.GL_RENDERER), profile());
	}

	/** {@code MC_GL_VERSION}, {@code MC_GLSL_VERSION}, the vendor and renderer macros and one per extension. */
	static Map<String, String> macros() {
		return GlMacros.of(GL11.glGetString(GL11.GL_VERSION), GL11.glGetString(GL20.GL_SHADING_LANGUAGE_VERSION),
			GL11.glGetString(GL11.GL_VENDOR), GL11.glGetString(GL11.GL_RENDERER), extensions());
	}

	private static List<String> extensions() {
		List<String> names = new ArrayList<>();
		int count = GL11.glGetInteger(GL30.GL_NUM_EXTENSIONS);
		for (int i = 0; i < count; i++) {
			String name = GL30.glGetStringi(GL11.GL_EXTENSIONS, i);
			if (name != null) {
				names.add(name);
			}
		}
		return names;
	}

	private static String profile() {
		if (!GL.getCapabilities().OpenGL32) {
			return "pre-3.2";
		}
		int mask = GL11.glGetInteger(GL32.GL_CONTEXT_PROFILE_MASK);
		return (mask & GL32.GL_CONTEXT_COMPATIBILITY_PROFILE_BIT) != 0 ? "compatibility" : "core";
	}
}
