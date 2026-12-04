package me.hazch.pvpclient.visual.post;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import org.lwjgl.opengl.GL20;

/** A GLSL program built from the module's shader files, with its uniform locations cached. */
final class ShaderProgram {

	private static final String FOLDER = "/assets/pvpclient-visual/shaders/";

	private final int program;
	private final Map<String, Integer> uniforms = new HashMap<>();

	private ShaderProgram(int program) {
		this.program = program;
	}

	/** @throws IllegalStateException when a file is missing or the driver rejects the code (with its log) */
	static ShaderProgram load(String vertexFile, String fragmentFile) {
		int vertex = compile(GL20.GL_VERTEX_SHADER, vertexFile);
		int fragment;
		try {
			fragment = compile(GL20.GL_FRAGMENT_SHADER, fragmentFile);
		} catch (IllegalStateException e) {
			GL20.glDeleteShader(vertex);
			throw e;
		}
		int program = GL20.glCreateProgram();
		GL20.glAttachShader(program, vertex);
		GL20.glAttachShader(program, fragment);
		GL20.glLinkProgram(program);
		// The program keeps the compiled code; the shader objects can go.
		GL20.glDetachShader(program, vertex);
		GL20.glDetachShader(program, fragment);
		GL20.glDeleteShader(vertex);
		GL20.glDeleteShader(fragment);
		if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == 0) {
			String log = GL20.glGetProgramInfoLog(program);
			GL20.glDeleteProgram(program);
			throw new IllegalStateException("Could not link " + fragmentFile + ": " + log.strip());
		}
		return new ShaderProgram(program);
	}

	private static int compile(int type, String file) {
		int shader = GL20.glCreateShader(type);
		GL20.glShaderSource(shader, read(file));
		GL20.glCompileShader(shader);
		if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == 0) {
			String log = GL20.glGetShaderInfoLog(shader);
			GL20.glDeleteShader(shader);
			throw new IllegalStateException("Could not compile " + file + ": " + log.strip());
		}
		return shader;
	}

	private static String read(String file) {
		try (InputStream in = ShaderProgram.class.getResourceAsStream(FOLDER + file)) {
			if (in == null) {
				throw new IllegalStateException("Missing shader " + file);
			}
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new IllegalStateException("Could not read shader " + file, e);
		}
	}

	void use() {
		GL20.glUseProgram(program);
	}

	/** Sampler {@code name} reads texture unit {@code unit}. Call after {@link #use()}. */
	void sampler(String name, int unit) {
		GL20.glUniform1i(location(name), unit);
	}

	void uniform(String name, float value) {
		GL20.glUniform1f(location(name), value);
	}

	void uniform(String name, float x, float y) {
		GL20.glUniform2f(location(name), x, y);
	}

	void uniform(String name, float x, float y, float z, float w) {
		GL20.glUniform4f(location(name), x, y, z, w);
	}

	private int location(String name) {
		return uniforms.computeIfAbsent(name, key -> GL20.glGetUniformLocation(program, key));
	}
}
