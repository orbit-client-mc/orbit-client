package me.hazch.pvpclient.performance.profiler;

import java.nio.file.Path;

import me.hazch.pvpclient.core.lang.KeyNames;
import me.hazch.pvpclient.core.module.FeatureKeys;
import me.hazch.pvpclient.performance.PerformanceTexts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.text.LiteralText;
import net.ornithemc.osl.keybinds.api.KeybindEvents;
import net.ornithemc.osl.keybinds.api.KeybindRegistry;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;
import org.lwjgl.input.Keyboard;

/**
 * Keys of the profiler, rebindable under Controls → "Orbit client": F7 shows the frame breakdown overlay, F6
 * records 30 s with Java Flight Recorder into {@code profiles/}.
 */
public final class ProfilerControls {

	private static final String PROFILES_DIR = "profiles";

	private static KeyBinding overlayKey;
	private static KeyBinding recordKey;

	private ProfilerControls() {
	}

	public static void install() {
		KeybindEvents.REGISTER_KEYBINDS.register(() -> {
			overlayKey = KeybindRegistry.register(
				KeyNames.register("Perfilador (overlay)", PerformanceTexts.KEY_PROFILER_OVERLAY), Keyboard.KEY_F7,
				KeyNames.CATEGORY);
			recordKey = KeybindRegistry.register(
				KeyNames.register("Perfilador (grabar 30 s)", PerformanceTexts.KEY_PROFILER_RECORD), Keyboard.KEY_F6,
				KeyNames.CATEGORY);
		});
		MinecraftClientEvents.TICK_END.register(ProfilerControls::tick);
	}

	/** "overlay / record" key bindings as they are now, for the module screen. */
	public static String keyNames() {
		return FeatureKeys.name(overlayKey) + " / " + FeatureKeys.name(recordKey);
	}

	/** The bindings, for the module screen to change them; null until the game registers them. */
	public static KeyBinding overlayBinding() {
		return overlayKey;
	}

	public static KeyBinding recordBinding() {
		return recordKey;
	}

	private static void tick(Minecraft minecraft) {
		if (overlayKey == null) {
			return;
		}
		while (overlayKey.consumeClick()) {
			boolean on = FrameProfiler.toggle();
			if (on && !minecraft.profiler.profiling) {
				minecraft.profiler.reset();
			}
		}
		while (recordKey.consumeClick()) {
			startRecording(minecraft);
		}
	}

	private static void startRecording(Minecraft minecraft) {
		Path directory = minecraft.gameDir.toPath().resolve(PROFILES_DIR);
		boolean started = FlightRecording.start(directory,
			result -> minecraft.executeTask(() -> chat(minecraft, "Perfil guardado: " + result)));
		chat(minecraft, started
			? "Grabando perfil " + FlightRecording.LENGTH.toSeconds() + " s... juega normal."
			: "Ya hay una grabación en curso.");
	}

	private static void chat(Minecraft minecraft, String message) {
		if (minecraft.gui != null) {
			minecraft.gui.getChat().addMessage(new LiteralText("[Orbit] " + message));
		}
	}
}
