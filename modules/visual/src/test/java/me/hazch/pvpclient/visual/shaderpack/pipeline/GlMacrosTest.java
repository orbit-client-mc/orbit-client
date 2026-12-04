package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GlMacrosTest {

	private static Map<String, String> macros(String gl, String glsl, String vendor, String renderer, String... extensions) {
		return GlMacros.of(gl, glsl, vendor, renderer, List.of(extensions));
	}

	@Test
	void versionsAreMajorTimesHundredPlusMinorTimesTen() {
		assertThat(macros("4.6.0 NVIDIA 551.23", "4.60 NVIDIA", "", "")).containsEntry("MC_GL_VERSION", "460").containsEntry("MC_GLSL_VERSION", "460");
		assertThat(macros("3.3", "1.20", "", "")).containsEntry("MC_GL_VERSION", "330").containsEntry("MC_GLSL_VERSION", "120");
		assertThat(macros("2.1 Mesa 23.1", "1.20", "", "")).containsEntry("MC_GL_VERSION", "210");
	}

	@Test
	void anUnreadableVersionLeavesTheMacroOut() {
		assertThat(macros("unknown", null, "", "")).doesNotContainKeys("MC_GL_VERSION", "MC_GLSL_VERSION");
	}

	@Test
	void theVendorIsRecognisedByItsName() {
		assertThat(macros("4.6", "4.6", "NVIDIA Corporation", "")).containsKey("MC_GL_VENDOR_NVIDIA").doesNotContainKey("MC_GL_VENDOR_AMD");
		assertThat(macros("4.6", "4.6", "ATI Technologies Inc.", "")).containsKeys("MC_GL_VENDOR_AMD", "MC_GL_VENDOR_ATI");
		assertThat(macros("4.6", "4.6", "Advanced Micro Devices, Inc.", "")).containsKey("MC_GL_VENDOR_AMD");
		assertThat(macros("4.6", "4.6", "Intel", "")).containsKey("MC_GL_VENDOR_INTEL");
		assertThat(macros("4.6", "4.6", "Mesa/X.org", "")).containsKeys("MC_GL_VENDOR_MESA", "MC_GL_VENDOR_XORG");
	}

	@Test
	void aWordInsideAnotherWordIsNotAVendor() {
		assertThat(macros("4.6", "4.6", "Operation Corporation", "")).doesNotContainKey("MC_GL_VENDOR_ATI");
	}

	@Test
	void theRendererIsRecognisedByItsName() {
		assertThat(macros("4.6", "4.6", "", "NVIDIA GeForce RTX 4070/PCIe/SSE2")).containsKey("MC_GL_RENDERER_GEFORCE");
		assertThat(macros("4.6", "4.6", "", "AMD Radeon RX 7800 XT")).containsKey("MC_GL_RENDERER_RADEON");
		assertThat(macros("4.6", "4.6", "", "Mesa Intel(R) UHD Graphics")).containsKeys("MC_GL_RENDERER_MESA", "MC_GL_RENDERER_INTEL");
	}

	@Test
	void extensionsLoseTheirGlPrefix() {
		Map<String, String> macros = macros("4.6", "4.6", "", "", "GL_ARB_shader_texture_lod", "GL_EXT_gpu_shader4");
		assertThat(macros).containsEntry("MC_GL_ARB_shader_texture_lod", "1").containsEntry("MC_GL_EXT_gpu_shader4", "1");
	}

	@Test
	void anExtensionWithOddCharactersIsSkippedNotInjected() {
		Map<String, String> macros = macros("4.6", "4.6", "", "", "GL_BAD NAME\n#define X", "GL_FINE");
		assertThat(macros).containsKey("MC_GL_FINE").hasSize(3);
	}

	@Test
	void everythingMayBeMissing() {
		assertThat(GlMacros.of(null, null, null, null, null)).isEmpty();
	}
}
