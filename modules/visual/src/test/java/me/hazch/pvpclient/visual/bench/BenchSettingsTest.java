package me.hazch.pvpclient.visual.bench;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Properties;
import org.junit.jupiter.api.Test;

class BenchSettingsTest {

	private static Properties with(String... keyValues) {
		Properties properties = new Properties();
		for (int i = 0; i < keyValues.length; i += 2) {
			properties.setProperty(keyValues[i], keyValues[i + 1]);
		}
		return properties;
	}

	@Test
	void isOffUnlessAskedFor() {
		assertThat(BenchSettings.from(new Properties()).enabled()).isFalse();
		assertThat(BenchSettings.from(with("pvpclient.bench", "false")).enabled()).isFalse();
		assertThat(BenchSettings.from(with("pvpclient.bench", "true")).enabled()).isTrue();
	}

	@Test
	void hasDefaultsForEverythingElse() {
		BenchSettings settings = BenchSettings.from(with("pvpclient.bench", "true"));

		assertThat(settings.frames()).isEqualTo(6000);
		assertThat(settings.warmupSeconds()).isEqualTo(45);
		assertThat(settings.warmupTicks()).isEqualTo(900);
		assertThat(settings.stands()).isEqualTo(48);
		assertThat(settings.exitWhenDone()).isTrue();
		assertThat(settings.label()).isEmpty();
		assertThat(settings.warnings()).isEmpty();
	}

	@Test
	void readsWhatIsGiven() {
		BenchSettings settings = BenchSettings.from(with("pvpclient.bench", "true", "pvpclient.bench.frames", "1200",
			"pvpclient.bench.warmup", "10", "pvpclient.bench.seed", "-77", "pvpclient.bench.stands", "0",
			"pvpclient.bench.exit", "false", "pvpclient.bench.label", "reuse-off"));

		assertThat(settings.frames()).isEqualTo(1200);
		assertThat(settings.warmupSeconds()).isEqualTo(10);
		assertThat(settings.seed()).isEqualTo(-77L);
		assertThat(settings.stands()).isZero();
		assertThat(settings.exitWhenDone()).isFalse();
		assertThat(settings.label()).isEqualTo("reuse-off");
		assertThat(settings.warnings()).isEmpty();
	}

	@Test
	void aNumberThatCannotBeReadGivesTheDefaultAndSaysSo() {
		BenchSettings settings = BenchSettings.from(with("pvpclient.bench.frames", "lots", "pvpclient.bench.seed", "x1"));

		assertThat(settings.frames()).isEqualTo(6000);
		assertThat(settings.seed()).isEqualTo(BenchSettings.DEFAULT_SEED);
		assertThat(settings.warnings()).hasSize(2).anyMatch(w -> w.contains("frames")).anyMatch(w -> w.contains("seed"));
	}

	@Test
	void aNumberOutOfRangeIsBroughtInsideAndSaysSo() {
		BenchSettings settings = BenchSettings.from(with("pvpclient.bench.frames", "5", "pvpclient.bench.stands", "9999",
			"pvpclient.bench.warmup", "0"));

		assertThat(settings.frames()).isEqualTo(BenchSettings.MIN_FRAMES);
		assertThat(settings.stands()).isEqualTo(BenchSettings.MAX_STANDS);
		assertThat(settings.warmupSeconds()).isEqualTo(BenchSettings.MIN_WARMUP_SECONDS);
		assertThat(settings.warnings()).hasSize(3);
	}

	@Test
	void theWorldFolderHoldsTheSeedSoAnotherSeedIsAnotherWorld() {
		assertThat(BenchSettings.from(with("pvpclient.bench.seed", "42")).worldFolder()).isEqualTo("pvpclient-bench-42");
		assertThat(BenchSettings.from(with("pvpclient.bench.seed", "43")).worldFolder()).isNotEqualTo("pvpclient-bench-42");
	}

	@Test
	void theLabelIsSafeInAFileName() {
		BenchSettings settings = BenchSettings.from(with("pvpclient.bench.label", "  A/B: ..\\x y  "));

		assertThat(settings.label()).matches("[a-z0-9._-]+").doesNotContain("/").doesNotContain("\\");
	}

	@Test
	void aLongLabelIsCut() {
		BenchSettings settings = BenchSettings.from(with("pvpclient.bench.label", "a".repeat(200)));

		assertThat(settings.label()).hasSize(BenchSettings.MAX_LABEL);
	}
}
