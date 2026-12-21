package me.hazch.pvpclient.cosmetics;

import static org.assertj.core.api.Assertions.assertThat;

import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureKey;
import me.hazch.pvpclient.core.module.Setting;
import org.junit.jupiter.api.Test;

class CosmeticsModuleTest {

	@Test
	void theCardsKeepTheIdsOf189AndShowOnlyDeclaredOptions() {
		CosmeticsModule module = new CosmeticsModule();

		assertThat(module.id()).isEqualTo("cosmetics");
		assertThat(module.features()).extracting(Feature::id).containsExactly("badges", "cape");
		assertThat(module.features()).flatExtracting(Feature::settings)
			.allSatisfy(setting -> assertThat(CosmeticsOptions.ALL).contains(((Setting) setting).option()));
	}

	@Test
	void theCapeCardOffersTheEditorKey() {
		Feature cape = new CosmeticsModule().features().get(1);

		assertThat(cape.keys()).extracting(FeatureKey::id).containsExactly("edit");
	}
}
