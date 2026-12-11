package me.hazch.pvpclient.performance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import me.hazch.pvpclient.core.module.Feature;
import org.junit.jupiter.api.Test;

/** The registry drops every feature of a module if one of them is invalid (a description over its limit, say), so the module checks itself. */
class PerformanceModuleFeaturesTest {

	@Test
	void everyFeatureIsValid() {
		assertThatCode(() -> new PerformanceModule().features()).doesNotThrowAnyException();
	}

	@Test
	void featureKeysAreUnique() {
		List<Feature> features = new PerformanceModule().features();
		Set<String> keys = new HashSet<>();
		features.forEach(feature -> assertThat(keys.add(feature.id())).as("duplicate feature " + feature.id()).isTrue());
	}

	@Test
	void everyOptionIsListedOnce() {
		assertThat(new HashSet<>(PerformanceOptions.ALL)).hasSize(PerformanceOptions.ALL.size());
	}
}
