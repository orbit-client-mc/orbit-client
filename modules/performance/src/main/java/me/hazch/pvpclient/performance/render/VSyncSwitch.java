package me.hazch.pvpclient.performance.render;

import java.util.function.Consumer;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.performance.PerformanceOptions;

/** Every place vanilla turns vsync on or off goes through here. */
public final class VSyncSwitch {

	private VSyncSwitch() {
	}

	/** @param vanilla {@code Display.setVSyncEnabled}, used when adaptive vsync is off or unsupported */
	public static void apply(boolean enabled, Consumer<Boolean> vanilla) {
		if (!enabled || !ClientConfig.get(PerformanceOptions.ADAPTIVE_VSYNC) || !VSync.tryEnableAdaptive()) {
			vanilla.accept(enabled);
		}
	}
}
