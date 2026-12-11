package me.hazch.pvpclient.performance.render;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;

class ArmorTexturesTest {

	private final List<String> built = new ArrayList<>();
	private final ArmorTextures<String> textures = new ArmorTextures<>(5, path -> {
		built.add(path);
		return path;
	});

	@Test
	void pathMatchesVanillaFormat() {
		for (String type : new String[] {null, "overlay"}) {
			for (boolean inner : new boolean[] {false, true}) {
				String vanilla = String.format(Locale.ROOT, "textures/models/armor/%s_layer_%d%s.png", "diamond", inner ? 2 : 1,
					type == null ? "" : String.format("_%s", type));
				assertThat(ArmorTextures.path("diamond", inner, type)).isEqualTo(vanilla);
			}
		}
	}

	@Test
	void buildsEachCombinationOnce() {
		String first = textures.get(4, "diamond", false, null);
		String again = textures.get(4, "diamond", false, null);

		assertThat(again).isSameAs(first);
		assertThat(built).containsExactly("textures/models/armor/diamond_layer_1.png");
	}

	@Test
	void keepsLayersAndOverlaySeparate() {
		textures.get(0, "leather", false, null);
		textures.get(0, "leather", true, null);
		textures.get(0, "leather", false, "overlay");
		textures.get(0, "leather", true, "overlay");

		assertThat(built).containsExactly(
			"textures/models/armor/leather_layer_1.png",
			"textures/models/armor/leather_layer_2.png",
			"textures/models/armor/leather_layer_1_overlay.png",
			"textures/models/armor/leather_layer_2_overlay.png");
	}

	@Test
	void leavesUnknownTypesAndTiersToVanilla() {
		assertThat(textures.get(0, "leather", false, "custom")).isNull();
		assertThat(textures.get(9, "modded", false, null)).isNull();
		assertThat(built).isEmpty();
	}
}
