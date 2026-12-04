package me.hazch.pvpclient.nametags;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.ConfigStore;
import me.hazch.pvpclient.performance.PerformanceModule;
import org.apache.logging.log4j.LogManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NameTagSettingTest {

	@TempDir
	Path folder;

	@BeforeEach
	void loadConfig() {
		ClientConfig.install(ConfigStore.load(folder.resolve("pvpclient.json"), new PerformanceModule().options(),
				LogManager.getLogger("prueba")));
		NameTagRendering.select(NameTagRendering.Mode.ON);
	}

	@AfterEach
	void restore() {
		NameTagRendering.select(NameTagRendering.Mode.ON);
	}

	@Test
	void switchingTheCardOffAndOnChangesTheModeAtTheNextPass() {
		ClientConfig.set(PerformanceModule.NAME_TAG_CACHE, false);
		NameTagRendering.followSetting();
		assertThat(NameTagRendering.mode()).isEqualTo(NameTagRendering.Mode.OFF);

		ClientConfig.set(PerformanceModule.NAME_TAG_CACHE, true);
		NameTagRendering.followSetting();
		assertThat(NameTagRendering.mode()).isEqualTo(NameTagRendering.Mode.ON);
	}

	@Test
	void theCommandSavesTheChoiceThatTheCardShows() {
		NameTagRendering.select(NameTagRendering.Mode.OFF);
		assertThat(ClientConfig.get(PerformanceModule.NAME_TAG_CACHE)).isFalse();

		NameTagRendering.select(NameTagRendering.Mode.VERIFY);
		assertThat(ClientConfig.get(PerformanceModule.NAME_TAG_CACHE)).isTrue();
		NameTagRendering.followSetting();
		assertThat(NameTagRendering.mode()).isEqualTo(NameTagRendering.Mode.VERIFY);
	}

	@Test
	void theReportCountsTheNamesOfTheFramesThatCounted() {
		assertThat(new NameTagTarget().detail(1_234, 10)).isEqualTo("Dibujos de nombres: 123.4 por fotograma");
	}

	@Test
	void theMeterOverridesTheModeWithoutSavingAnything() {
		NameTagTarget target = new NameTagTarget();

		target.force(false);
		assertThat(NameTagRendering.effectiveMode()).isEqualTo(NameTagRendering.Mode.OFF);
		assertThat(ClientConfig.get(PerformanceModule.NAME_TAG_CACHE)).isTrue();

		NameTagRendering.select(NameTagRendering.Mode.OFF);
		target.force(true);
		assertThat(NameTagRendering.effectiveMode()).isEqualTo(NameTagRendering.Mode.ON);

		target.release();
		assertThat(NameTagRendering.effectiveMode()).isEqualTo(NameTagRendering.Mode.OFF);
	}
}
