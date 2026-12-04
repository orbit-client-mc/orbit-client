package me.hazch.pvpclient.visual.shaderpack.gbuffers;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a shader pack's {@code gbuffers_terrain} sources (GLSL 1.20, written for OptiFine's fixed-function inputs) into
 * GLSL 3.30 compatibility sources that read Celeritas's chunk vertex instead. The text is only rewritten here; the
 * {@code #import} lines are resolved by Celeritas's own shader loader when it compiles the result.
 *
 * <p>The pack's {@code main} is kept as {@code pvc_packMain}; a wrapper {@code main} first decodes the vertex into the
 * globals the pack expects ({@code gl_Vertex} becomes {@code pvc_Vertex} and so on, {@code mc_Entity} and friends are
 * filled in) and then calls it.
 */
public final class TerrainTranslator {

	private static final String VERSION_LINE = "#version 330 compatibility";

	/**
	 * A line that asks for one of Celeritas's own shader files. Its loader acts on such a line wherever it is (even inside a comment),
	 * and the text here is a downloaded pack's, which has no business asking: it is turned into a comment before the loader sees it.
	 */
	private static final Pattern IMPORT = Pattern.compile("(?m)^([ \\t]*+)#([ \\t]*+)import\\b");
	private static final Pattern VERSION = Pattern.compile("(?m)^[ \\t]*#[ \\t]*version[^\\n]*");
	private static final Pattern EXTENSION = Pattern.compile("(?m)^[ \\t]*#[ \\t]*extension[ \\t]+([A-Za-z0-9_]+)[ \\t]*:[ \\t]*\\w+[^\\n]*");
	private static final Pattern ATTRIBUTE = Pattern.compile(
		"(?m)^([ \\t]*)attribute[ \\t]+(?:(?:highp|mediump|lowp)[ \\t]+)?(float|vec2|vec3|vec4)[ \\t]+(\\w+)[ \\t]*;");
	/** Possessive, because the text is a downloaded pack's: gaps that can give characters back to each other make this quadratic. */
	private static final Pattern MAIN = Pattern.compile("\\bvoid\\s++main\\s*+\\(\\s*+(?:void\\s*+)?\\)");
	private static final Pattern TEXTURE_MATRIX = Pattern.compile("\\bgl_TextureMatrix\\s*\\[\\s*(\\d+)\\s*\\]");
	private static final Pattern FTRANSFORM = Pattern.compile("\\bftransform\\s*\\(\\s*\\)");
	private static final Pattern OTHER_TEXTURE_UNIT =Pattern.compile("\\bgl_MultiTexCoord[2-7]\\b");

	private static final String[][] BUILTINS = {
		{"gl_ModelViewProjectionMatrix", "(u_ProjectionMatrix * u_ModelViewMatrix)"},
		{"gl_ModelViewMatrixInverse", "pvc_ModelViewMatrixInverse"},
		{"gl_ProjectionMatrixInverse", "pvc_ProjectionMatrixInverse"},
		{"gl_ModelViewMatrix", "u_ModelViewMatrix"},
		{"gl_ProjectionMatrix", "u_ProjectionMatrix"},
		{"gl_NormalMatrix", "pvc_NormalMatrix"},
		{"gl_Vertex", "pvc_Vertex"},
		{"gl_Color", "pvc_Color"},
		{"gl_Normal", "pvc_Normal"},
		{"gl_MultiTexCoord0", "pvc_MultiTexCoord0"},
		{"gl_MultiTexCoord1", "pvc_MultiTexCoord1"},
	};

	private static final String PRELUDE = """
		#import <sodium:include/chunk_vertex.glsl>
		#import <sodium:include/chunk_matrices.glsl>

		uniform vec3 u_RegionOffset;
		uniform mat3 pvc_NormalMatrix;
		uniform mat4 pvc_ModelViewMatrixInverse;
		uniform mat4 pvc_ProjectionMatrixInverse;

		// OptiFine's texture matrices: none for the block atlas, and vanilla's scale-and-offset for the lightmap unit.
		const mat4 pvc_TextureMatrix0 = mat4(1.0);
		const mat4 pvc_TextureMatrix1 = mat4(
			vec4(0.00390625, 0.0, 0.0, 0.0), vec4(0.0, 0.00390625, 0.0, 0.0),
			vec4(0.0, 0.0, 0.00390625, 0.0), vec4(0.03125, 0.03125, 0.03125, 1.0));

		vec4 pvc_Vertex;
		vec4 pvc_Color;
		vec3 pvc_Normal;
		vec4 pvc_MultiTexCoord0;
		vec4 pvc_MultiTexCoord1;
		""";

	private static final String WRAPPER_HEAD = """

		void main() {
			_vert_init();
			pvc_Vertex = vec4(_vert_position + u_RegionOffset + _get_draw_translation(_draw_id), 1.0);
			pvc_Color = _vert_color;
			pvc_MultiTexCoord0 = vec4(_vert_tex_diffuse_coord, 0.0, 1.0);
			pvc_MultiTexCoord1 = vec4(vec2(_vert_tex_light_coord), 0.0, 1.0);
			pvc_Normal = _vert_pack_normal;
		""";

	private TerrainTranslator() {
	}

	public static String vertex(String packSource) {
		Header header = header(packSource);
		String body = header.body();

		List<Attribute> attributes = new ArrayList<>();
		body = replaceAttributes(body, attributes);
		for (String[] builtin : BUILTINS) {
			body = replaceWord(body, builtin[0], builtin[1]);
		}
		body = OTHER_TEXTURE_UNIT.matcher(body).replaceAll("vec4(0.0, 0.0, 0.0, 1.0)");
		body = FTRANSFORM.matcher(body).replaceAll(Matcher.quoteReplacement("(u_ProjectionMatrix * u_ModelViewMatrix * pvc_Vertex)"));
		body = replaceTextureMatrices(body);
		// Every main, not the first: a pack that keeps both stages in one file (BSL, Complementary...) has one for each stage
		// under #ifdef, and the one that is switched on may well be the second.
		body = MAIN.matcher(body).replaceAll("void pvc_packMain()");

		StringBuilder out = new StringBuilder(header.text()).append(PRELUDE).append(body);
		if (!body.endsWith("\n")) {
			out.append('\n');
		}
		out.append(WRAPPER_HEAD);
		for (Attribute attribute : attributes) {
			String assignment = attribute.assignment();
			if (assignment != null) {
				out.append("#ifdef PVC_HAS_").append(attribute.name()).append('\n')
					.append('\t').append(attribute.name()).append(" = ").append(assignment).append(";\n")
					.append("#endif\n");
			}
		}
		out.append("\tpvc_packMain();\n}\n");
		return out.toString();
	}

	public static String fragment(String packSource) {
		Header header = header(packSource);
		return header.text() + header.body();
	}

	private record Header(String text, String body) {
	}

	/** The new version line and the hoisted extension directives, and the pack text without either. */
	private static Header header(String packSource) {
		String body = VERSION.matcher(IMPORT.matcher(packSource).replaceAll("$1//#$2import")).replaceAll("");
		Set<String> extensions = new LinkedHashSet<>();
		Matcher matcher = EXTENSION.matcher(body);
		while (matcher.find()) {
			extensions.add(matcher.group(1));
		}
		body = EXTENSION.matcher(body).replaceAll("");
		StringBuilder text = new StringBuilder(VERSION_LINE).append('\n');
		for (String extension : extensions) {
			text.append("#extension ").append(extension).append(" : enable\n");
		}
		return new Header(text.toString(), body);
	}

	private record Attribute(String type, String name) {

		/** What the wrapper assigns to the global, or null if the global just keeps its zero value. */
		String assignment() {
			String source = switch (name) {
				case "mc_Entity" -> switch (type) {
					case "float" -> "_vert_pack_block_id";
					case "vec2" -> "vec2(_vert_pack_block_id, 0.0)";
					case "vec3" -> "vec3(_vert_pack_block_id, 0.0, 0.0)";
					default -> "vec4(_vert_pack_block_id, 0.0, 0.0, 0.0)";
				};
				case "mc_midTexCoord" -> switch (type) {
					case "float" -> "_vert_pack_mid_tex_coord.x";
					case "vec2" -> "_vert_pack_mid_tex_coord";
					case "vec3" -> "vec3(_vert_pack_mid_tex_coord, 0.0)";
					default -> "vec4(_vert_pack_mid_tex_coord, 0.0, 1.0)";
				};
				case "at_tangent" -> switch (type) {
					case "float" -> "_vert_pack_tangent.x";
					case "vec2" -> "_vert_pack_tangent.xy";
					case "vec3" -> "_vert_pack_tangent.xyz";
					default -> "_vert_pack_tangent";
				};
				default -> null;
			};
			return source;
		}
	}

	private static String replaceAttributes(String body, List<Attribute> found) {
		Matcher matcher = ATTRIBUTE.matcher(body);
		StringBuilder out = new StringBuilder();
		while (matcher.find()) {
			Attribute attribute = new Attribute(matcher.group(2), matcher.group(3));
			String replacement;
			if (attribute.assignment() != null) {
				if (found.stream().noneMatch(a -> a.name().equals(attribute.name()))) {
					found.add(attribute);
				}
				// The marker is defined only where the preprocessor reaches this line, so the wrapper assigns the
				// global only when the pack's own #if conditions declared it.
				replacement = matcher.group(1) + attribute.type() + " " + attribute.name() + ";\n#define PVC_HAS_" + attribute.name();
			} else {
				replacement = matcher.group(1) + attribute.type() + " " + attribute.name() + " = " + zero(attribute.type()) + ";";
			}
			matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
		}
		matcher.appendTail(out);
		return out.toString();
	}

	private static String zero(String type) {
		return "float".equals(type) ? "0.0" : type + "(0.0)";
	}

	private static String replaceTextureMatrices(String body) {
		Matcher matcher = TEXTURE_MATRIX.matcher(body);
		StringBuilder out = new StringBuilder();
		while (matcher.find()) {
			String unit = matcher.group(1);
			String replacement = "0".equals(unit) ? "pvc_TextureMatrix0" : "1".equals(unit) ? "pvc_TextureMatrix1" : "mat4(1.0)";
			matcher.appendReplacement(out, replacement);
		}
		matcher.appendTail(out);
		return out.toString();
	}

	/** Replaces whole identifiers only, so {@code gl_Vertex} does not touch {@code gl_VertexID}. */
	private static String replaceWord(String text, String word, String replacement) {
		return Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(word) + "(?![A-Za-z0-9_])")
			.matcher(text).replaceAll(Matcher.quoteReplacement(replacement));
	}
}
