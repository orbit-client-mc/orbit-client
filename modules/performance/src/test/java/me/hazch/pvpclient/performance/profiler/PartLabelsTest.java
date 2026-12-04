package me.hazch.pvpclient.performance.profiler;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PartLabelsTest {

	@Test
	void aLayerIsLabelledWithItsSimpleName() {
		assertThat(PartLabels.layer(String.class)).isEqualTo("capa String");
	}

	@Test
	void theSameLabelInstanceIsReusedForTheSameClass() {
		assertThat(PartLabels.layer(Integer.class)).isSameAs(PartLabels.layer(Integer.class));
	}

	@Test
	void aPartOutsideTheShadowPassKeepsItsLabel() {
		assertThat(PartLabels.forPass(PartLabels.PLAYER_MODEL, false)).isSameAs(PartLabels.PLAYER_MODEL);
	}

	@Test
	void aPartInTheShadowPassIsToldApartFromTheMainPass() {
		assertThat(PartLabels.forPass("jugador: modelo", true)).isEqualTo("sombra · jugador: modelo");
	}

	@Test
	void theShadowLabelOfAPartIsBuiltOnce() {
		assertThat(PartLabels.forPass("capa X", true)).isSameAs(PartLabels.forPass("capa X", true));
	}
}
