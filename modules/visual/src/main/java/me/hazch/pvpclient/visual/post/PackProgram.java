package me.hazch.pvpclient.visual.post;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import me.hazch.pvpclient.visual.shaderpack.pipeline.SourceFinalizer;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformKind;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfFloat;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfIVec2;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfInt;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfMat4;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfVec2;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfVec3;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfVec4;
import me.hazch.pvpclient.visual.shaderpack.source.PackText;
import org.lwjgl.opengl.GL20;

/**
 * A program of a shader pack, built from source text, with the uniforms the driver says it actually uses (the
 * compiler drops the ones it does not read, so asking by name would only find zeros).
 */
final class PackProgram {

	/** A uniform of the program. {@code kind} says how it may be set; arrays and built-ins are not listed. */
	record Uniform(String name, UniformKind kind, int location) {
	}

	private static final String ARRAY_SUFFIX = "[0]";
	private static final int MAX_NAME_LENGTH = 256;
	private static final int MAX_LOG_CHARS = 4_000;

	private final int program;
	private final List<Uniform> uniforms;

	private PackProgram(int program, List<Uniform> uniforms) {
		this.program = program;
		this.uniforms = uniforms;
	}

	/**
	 * @param label a name for messages, such as {@code composite1}
	 * @throws IllegalStateException when the driver rejects the code, with its log
	 */
	static PackProgram build(String label, SourceFinalizer.Finished vertex, SourceFinalizer.Finished fragment) {
		int vertexShader = compile(GL20.GL_VERTEX_SHADER, label + ".vsh", vertex);
		int fragmentShader;
		try {
			fragmentShader = compile(GL20.GL_FRAGMENT_SHADER, label + ".fsh", fragment);
		} catch (IllegalStateException e) {
			GL20.glDeleteShader(vertexShader);
			throw e;
		}
		int program = GL20.glCreateProgram();
		GL20.glAttachShader(program, vertexShader);
		GL20.glAttachShader(program, fragmentShader);
		GL20.glLinkProgram(program);
		GL20.glDetachShader(program, vertexShader);
		GL20.glDetachShader(program, fragmentShader);
		GL20.glDeleteShader(vertexShader);
		GL20.glDeleteShader(fragmentShader);
		if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == 0) {
			String log = driverLog(GL20.glGetProgramInfoLog(program));
			GL20.glDeleteProgram(program);
			throw new IllegalStateException("Could not link " + label + ": " + log);
		}
		return new PackProgram(program, readUniforms(program));
	}

	private static int compile(int type, String file, SourceFinalizer.Finished finished) {
		int shader = GL20.glCreateShader(type);
		GL20.glShaderSource(shader, finished.source());
		GL20.glCompileShader(shader);
		if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == 0) {
			String log = driverLog(GL20.glGetShaderInfoLog(shader));
			GL20.glDeleteShader(shader);
			throw new IllegalStateException("Could not compile " + file + " (line numbers count the "
				+ finished.addedLines() + " lines of MC_ macros added after #version, and any #include is already pasted in): "
				+ log);
		}
		return shader;
	}

	/**
	 * What the driver said about a program. A shader can make it say anything (an {@code #error} line is echoed), so it
	 * is cleaned and cut before it reaches the log.
	 */
	private static String driverLog(String log) {
		return PackText.clean(log.strip(), MAX_LOG_CHARS);
	}

	private static List<Uniform> readUniforms(int program) {
		int count = GL20.glGetProgrami(program, GL20.GL_ACTIVE_UNIFORMS);
		// LWJGL allocates the name buffer on its 64 KB thread stack: a driver that reports a huge longest name would
		// make that throw an Error. A name cut short fails glGetUniformLocation below and the uniform is skipped.
		int longest = Math.min(Math.max(GL20.glGetProgrami(program, GL20.GL_ACTIVE_UNIFORM_MAX_LENGTH), 2), MAX_NAME_LENGTH);
		IntBuffer size = ByteBuffer.allocateDirect(Integer.BYTES).order(ByteOrder.nativeOrder()).asIntBuffer();
		IntBuffer type = ByteBuffer.allocateDirect(Integer.BYTES).order(ByteOrder.nativeOrder()).asIntBuffer();
		List<Uniform> found = new ArrayList<>();
		for (int index = 0; index < count; index++) {
			String name = GL20.glGetActiveUniform(program, index, longest, size, type);
			if (name.startsWith("gl_")) {
				continue;
			}
			boolean array = size.get(0) > 1 || name.endsWith(ARRAY_SUFFIX);
			String base = name.endsWith(ARRAY_SUFFIX) ? name.substring(0, name.length() - ARRAY_SUFFIX.length()) : name;
			UniformKind kind = array ? UniformKind.OTHER : UniformKind.of(type.get(0));
			int location = GL20.glGetUniformLocation(program, name);
			if (location >= 0) {
				found.add(new Uniform(base, kind, location));
			}
		}
		return List.copyOf(found);
	}

	List<Uniform> uniforms() {
		return uniforms;
	}

	/** The uniforms of a program someone else built and owns (Celeritas's, for the terrain), which must be in use or linked. */
	static List<Uniform> uniformsOf(int program) {
		return readUniforms(program);
	}

	/** Sets each uniform of {@code uniforms} that {@code values} has a value of the right kind for; the program must be in use. */
	static void apply(List<Uniform> uniforms, Map<String, UniformValue> values) {
		for (Uniform uniform : uniforms) {
			UniformValue value = values.get(uniform.name());
			if (value != null && uniform.kind().accepts(value)) {
				set(uniform, value);
			}
		}
	}

	/** The call is chosen by what the shader declared: a {@code float} uniform given a whole number needs {@code glUniform1f}. */
	private static void set(Uniform uniform, UniformValue value) {
		int location = uniform.location();
		if (uniform.kind() == UniformKind.FLOAT && value instanceof OfInt whole) {
			GL20.glUniform1f(location, whole.value());
			return;
		}
		if (uniform.kind() == UniformKind.VEC2 && value instanceof OfIVec2 whole) {
			GL20.glUniform2f(location, whole.x(), whole.y());
			return;
		}
		switch (value) {
			case OfFloat v -> GL20.glUniform1f(location, v.value());
			case OfInt v -> GL20.glUniform1i(location, v.value());
			case OfIVec2 v -> GL20.glUniform2i(location, v.x(), v.y());
			case OfVec2 v -> GL20.glUniform2f(location, v.x(), v.y());
			case OfVec3 v -> GL20.glUniform3f(location, v.x(), v.y(), v.z());
			case OfVec4 v -> GL20.glUniform4f(location, v.x(), v.y(), v.z(), v.w());
			case OfMat4 v -> GL20.glUniformMatrix4fv(location, false, v.values());
		}
	}

	/** How many texture units the program's samplers need. */
	int samplerCount() {
		return (int) uniforms.stream().filter(uniform -> uniform.kind().isSampler()).count();
	}

	void use() {
		GL20.glUseProgram(program);
	}

	/** Whether this is the program the context draws with, which a uniform may be set on without a program change. */
	boolean isInUse() {
		return GL20.glGetInteger(GL20.GL_CURRENT_PROGRAM) == program;
	}

	void delete() {
		GL20.glDeleteProgram(program);
	}
}
