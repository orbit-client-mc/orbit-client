package me.hazch.pvpclient.performance.render.humanoid;

import static org.assertj.core.api.Assertions.assertThat;

import net.minecraft.client.render.model.Model;
import net.minecraft.client.render.model.entity.ArmorStandArmorModel;
import net.minecraft.client.render.model.entity.ArmorStandModel;
import net.minecraft.client.render.model.entity.HumanoidModel;
import net.minecraft.client.render.model.entity.PlayerModel;
import net.minecraft.client.render.model.entity.ZombieModel;
import net.minecraft.entity.Entity;
import org.junit.jupiter.api.Test;

class ModelEligibilityTest {

	/** A humanoid that draws its own way. */
	abstract static class OwnRender extends HumanoidModel {
		@Override
		public void render(Entity entity, float a, float b, float c, float d, float e, float f) {
		}
	}

	/** Below a class that renders its own way, keeping render is not enough. */
	abstract static class BelowOwnRender extends OwnRender {
	}

	@Test
	void humanoidAndPlayerModelsKeepTheirRender() {
		assertThat(ModelEligibility.keepsHumanoidRender(HumanoidModel.class)).isTrue();
		assertThat(ModelEligibility.keepsHumanoidRender(PlayerModel.class)).isTrue();
	}

	@Test
	void armourModelsThatOnlyChangeThePoseQualify() {
		assertThat(ModelEligibility.keepsHumanoidRender(ArmorStandArmorModel.class)).isTrue();
		assertThat(ModelEligibility.keepsHumanoidRender(ZombieModel.class)).isTrue();
	}

	@Test
	void aSubclassWithItsOwnRenderStaysVanilla() {
		assertThat(ModelEligibility.keepsHumanoidRender(ArmorStandModel.class)).isFalse();
		assertThat(ModelEligibility.keepsHumanoidRender(OwnRender.class)).isFalse();
		assertThat(ModelEligibility.keepsHumanoidRender(BelowOwnRender.class)).isFalse();
	}

	@Test
	void nonHumanoidModelsStayVanilla() {
		assertThat(ModelEligibility.keepsHumanoidRender(Model.class)).isFalse();
		assertThat(ModelEligibility.keepsHumanoidRender(Object.class)).isFalse();
	}
}
