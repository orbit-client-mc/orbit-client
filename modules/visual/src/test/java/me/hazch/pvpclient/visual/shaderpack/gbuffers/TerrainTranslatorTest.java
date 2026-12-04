package me.hazch.pvpclient.visual.shaderpack.gbuffers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class TerrainTranslatorTest {

	private static final String SILDURS_LIKE_VERTEX = """
		#version 120

		#define gbuffers_terrain
		varying vec4 color;
		varying vec4 texcoord;
		attribute vec4 mc_Entity;
		attribute vec4 mc_midTexCoord;
		uniform vec3 cameraPosition;
		uniform mat4 gbufferModelViewInverse;
		#if nMap >= 1
		attribute vec4 at_tangent;
		#endif

		void main() {
			texcoord.xy = (gl_MultiTexCoord0).xy;
			texcoord.zw = gl_MultiTexCoord1.xy/255.0;
			vec4 position = gbufferModelViewInverse * gl_ModelViewMatrix * gl_Vertex;
			vec3 n = normalize(gl_NormalMatrix * gl_Normal);
			color = gl_Color;
			if (mc_Entity.x == 10018.0) position.y += 1.0;
			gl_Position = gl_ProjectionMatrix * gbufferModelView * position;
		}
		""";

	@Test
	void vertexShaderIsMovedToVersion330Compatibility() {
		String out = TerrainTranslator.vertex(SILDURS_LIKE_VERTEX);
		assertThat(out).startsWith("#version 330 compatibility");
		assertThat(out).doesNotContain("#version 120");
	}

	@Test
	void fixedFunctionInputsAreReplacedByTheDecodedChunkVertex() {
		String out = TerrainTranslator.vertex(SILDURS_LIKE_VERTEX);
		assertThat(out).contains("pvc_Vertex", "pvc_Color", "pvc_Normal", "pvc_NormalMatrix", "pvc_MultiTexCoord0", "pvc_MultiTexCoord1");
		assertThat(out).contains("u_ModelViewMatrix", "u_ProjectionMatrix");
		assertThat(out).doesNotContainPattern("\\bgl_Vertex\\b");
		assertThat(out).doesNotContainPattern("\\bgl_Color\\b");
		assertThat(out).doesNotContainPattern("\\bgl_Normal\\b");
		assertThat(out).doesNotContainPattern("\\bgl_ModelViewMatrix\\b");
		assertThat(out).doesNotContainPattern("\\bgl_ProjectionMatrix\\b");
		assertThat(out).doesNotContainPattern("\\bgl_MultiTexCoord[01]\\b");
	}

	@Test
	void builtinsThatMerelyStartWithAReplacedNameAreLeftAlone() {
		String out = TerrainTranslator.vertex("""
			#version 120
			void main() { int a = gl_VertexID; gl_Position = vec4(gl_Vertex.xyz, 1.0); }
			""");
		assertThat(out).contains("gl_VertexID");
		assertThat(out).contains("gl_Position");
	}

	@Test
	void attributesBecomeGlobalsThatTheWrapperFills() {
		String out = TerrainTranslator.vertex(SILDURS_LIKE_VERTEX);
		assertThat(out).doesNotContainPattern("(?m)^\\s*attribute\\s");
		assertThat(out).containsPattern("(?m)^vec4 mc_Entity;");
		assertThat(out).containsPattern("(?m)^vec4 mc_midTexCoord;");
		assertThat(out).contains("mc_Entity = vec4(_vert_pack_block_id");
		assertThat(out).contains("mc_midTexCoord = vec4(_vert_pack_mid_tex_coord");
	}

	@Test
	void attributesTheShaderDoesNotDeclareAreNotAssigned() {
		String out = TerrainTranslator.vertex("""
			#version 120
			void main() { gl_Position = gl_ModelViewMatrix * gl_Vertex; }
			""");
		assertThat(out).doesNotContain("mc_Entity =");
		assertThat(out).doesNotContain("at_tangent =");
	}

	@Test
	void narrowerAttributeTypesTakeTheLeadingComponents() {
		String out = TerrainTranslator.vertex("""
			#version 120
			attribute vec2 mc_midTexCoord;
			attribute float mc_Entity;
			attribute vec3 at_tangent;
			void main() { gl_Position = vec4(0.0); }
			""");
		assertThat(out).contains("mc_midTexCoord = _vert_pack_mid_tex_coord;");
		assertThat(out).contains("mc_Entity = _vert_pack_block_id;");
		assertThat(out).contains("at_tangent = _vert_pack_tangent.xyz;");
	}

	@Test
	void anAttributeWeDoNotKnowIsDeclaredAndLeftAtZero() {
		String out = TerrainTranslator.vertex("""
			#version 120
			attribute vec3 at_midBlock;
			void main() { gl_Position = vec4(at_midBlock, 1.0); }
			""");
		assertThat(out).containsPattern("(?m)^vec3 at_midBlock\\s*=\\s*vec3\\(0\\.0\\);");
	}

	@Test
	void theShadersMainIsRenamedAndAWrapperCallsItAfterDecodingTheVertex() {
		String out = TerrainTranslator.vertex(SILDURS_LIKE_VERTEX);
		assertThat(out).contains("void pvc_packMain()");
		assertThat(out).doesNotContainPattern("void\\s+main\\s*\\(\\)\\s*\\{\\s*texcoord");
		int wrapper = out.lastIndexOf("void main()");
		assertThat(wrapper).isGreaterThan(out.indexOf("void pvc_packMain()"));
		String body = out.substring(wrapper);
		assertThat(body.indexOf("_vert_init();")).isLessThan(body.indexOf("pvc_packMain();"));
		assertThat(body).contains("pvc_Vertex = vec4(");
		assertThat(body).contains("u_RegionOffset");
	}

	@Test
	void aPackWithOneMainPerStageInTheSameFileIsRenamedWhicheverIsSwitchedOn() {
		String out = TerrainTranslator.vertex("""
			#version 130
			#define VERTEX_SHADER
			#ifdef FRAGMENT_SHADER
			void main() { gl_FragData[0] = vec4(1.0); }
			#endif
			#ifdef VERTEX_SHADER
			void main() { gl_Position = gl_ProjectionMatrix * gl_ModelViewMatrix * gl_Vertex; }
			#endif
			""");

		assertThat(out).contains("void pvc_packMain() { gl_FragData[0]").contains("void pvc_packMain() { gl_Position");
		// The only main left is the wrapper's, and it comes last.
		assertThat(out.indexOf("void main()")).isEqualTo(out.lastIndexOf("void main()"));
		assertThat(out.lastIndexOf("void main()")).isGreaterThan(out.lastIndexOf("void pvc_packMain()"));
	}

	@Test
	void celeritasLibrariesAreImportedBeforeThePackCode() {
		String out = TerrainTranslator.vertex(SILDURS_LIKE_VERTEX);
		assertThat(out.indexOf("#import <sodium:include/chunk_vertex.glsl>")).isPositive()
			.isLessThan(out.indexOf("void pvc_packMain()"));
		assertThat(out).contains("#import <sodium:include/chunk_matrices.glsl>");
	}

	@Test
	void extensionDirectivesAreHoistedAboveEveryDeclaration() {
		String out = TerrainTranslator.vertex("""
			#version 120
			uniform float x;
			#if 1
			#extension GL_ARB_shader_texture_lod : require
			#endif
			void main() { gl_Position = vec4(x); }
			""");
		int extension = out.indexOf("#extension GL_ARB_shader_texture_lod : enable");
		assertThat(extension).isPositive();
		assertThat(extension).isLessThan(out.indexOf("pvc_Vertex;"));
		assertThat(out).doesNotContain(": require");
		assertThat(out.indexOf("#extension")).isEqualTo(out.lastIndexOf("#extension"));
	}

	@Test
	void ftransformAndTheTextureMatricesAreExpanded() {
		String out = TerrainTranslator.vertex("""
			#version 120
			void main() {
				gl_Position = ftransform();
				vec2 lm = (gl_TextureMatrix[1] * gl_MultiTexCoord1).st;
				vec2 uv = (gl_TextureMatrix[0] * gl_MultiTexCoord0).st;
			}
			""");
		assertThat(out).doesNotContain("ftransform").doesNotContain("gl_TextureMatrix");
		assertThat(out).contains("pvc_TextureMatrix1").contains("pvc_TextureMatrix0");
	}

	@Test
	void textureUnitsWeDoNotHaveBecomeAConstant() {
		String out = TerrainTranslator.vertex("""
			#version 120
			void main() { vec4 a = gl_MultiTexCoord3; gl_Position = a; }
			""");
		assertThat(out).doesNotContainPattern("\\bgl_MultiTexCoord3\\b");
	}

	@Test
	void fragmentShaderOnlyGetsTheNewVersionAndHoistedExtensions() {
		String fragment = """
			#version 120
			/* DRAWBUFFERS:01 */
			uniform sampler2D texture;
			varying vec4 texcoord;
			#if 1
			#extension GL_ARB_shader_texture_lod : enable
			#endif
			void main() {
				gl_FragData[0] = texture2D(texture, texcoord.xy);
				gl_FragData[1] = vec4(1.0);
			}
			""";
		String out = TerrainTranslator.fragment(fragment);
		assertThat(out).startsWith("#version 330 compatibility");
		assertThat(out).contains("gl_FragData[0] = texture2D(texture, texcoord.xy);");
		assertThat(out).contains("DRAWBUFFERS:01");
		assertThat(out.indexOf("#extension GL_ARB_shader_texture_lod : enable")).isLessThan(out.indexOf("uniform sampler2D texture;"));
	}

	@Test
	void packWithoutVersionLineIsStillTranslated() {
		String out = TerrainTranslator.vertex("void main() { gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex; }\n");
		assertThat(out).startsWith("#version 330 compatibility");
		assertThat(out).doesNotContain("gl_ModelViewProjectionMatrix");
	}

	@Test
	void sourcesAreNotChangedByTranslatingTwice() {
		String once = TerrainTranslator.vertex(SILDURS_LIKE_VERTEX);
		assertThat(TerrainTranslator.vertex(SILDURS_LIKE_VERTEX)).isEqualTo(once);
	}


	@Test
	void aLineThatAsksForOneOfCeleritassFilesIsTurnedIntoAComment() {
		String pack = "#version 120\n#import <a:b>\n  # import <c:d>\n/*\n#import <e:f>\n*/\nvoid main() {}\n";

		for (String out : new String[] {TerrainTranslator.vertex(pack), TerrainTranslator.fragment(pack)}) {
			assertThat(out.lines().map(String::strip)).noneMatch(line -> line.startsWith("#import <a:b>") || line.startsWith("# import <c:d>")
				|| line.startsWith("#import <e:f>"));
			assertThat(out).contains("//#import <a:b>").contains("//# import <c:d>").contains("//#import <e:f>");
		}
	}

	@Test
	void aMainWithAHugeGapIsNotWorkedOutInQuadraticTime() {
		String pack = "// void main(" + " ".repeat(200_000) + "x\nvoid  main ( void ) { }\n";

		String out = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> TerrainTranslator.vertex(pack));

		assertThat(out).contains("void pvc_packMain()");
	}
}
