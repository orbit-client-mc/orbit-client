package me.hazch.pvpclient.performance.profiler;

import java.nio.file.Path;

import net.minecraft.client.Minecraft;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.text.LiteralText;
import net.ornithemc.osl.keybinds.api.KeybindEvents;
import net.ornithemc.osl.keybinds.api.KeybindRegistry;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;
import org.lwjgl.input.Keyboard;

/**
 * Keys of the profiler, rebindable under Controls → "PvPClient": F7 shows the frame breakdown overlay, F6
 * records 30 s with Java Flight Recorder into {@code profiles/}.
 */
public final class ProfilerControls {

	private static final String CATEGORY = "PvPClient";
	private static final String PROFILES_DIR = "profiles";

	private static KeyBinding overlayKey;
	private static KeyBinding recordKey;

	private ProfilerControls() {
	}

	public static void install() {
		KeybindEvents.REGISTER_KEYBINDS.register(() -> {
			overlayKey = KeybindRegistry.register("Perfilador (overlay)", Keyboard.KEY_F7, CATEGORY);
			recordKey = KeybindRegistry.register("Perfilador (grabar 30 s)", Keyboard.KEY_F6, CATEGORY);
		});
		MinecraftClientEvents.TICK_END.register(ProfilerControls::tick);
	}

	/** "overlay / record" key bindings as they are now, for the module screen. */
	public static String keyNames() {
		return name(overlayKey) + " / " + name(recordKey);
	}

	private static String name(KeyBinding key) {
		return key == null ? "-" : GameOptions.getKeyName(key.getKeyCode());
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
			minecraft.gui.getChat().addMessage(new LiteralText("[PvPClient] " + message));
		}
	}
}
