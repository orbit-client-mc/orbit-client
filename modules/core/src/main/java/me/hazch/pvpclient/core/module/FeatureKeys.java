package me.hazch.pvpclient.core.module;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

import me.hazch.pvpclient.core.CoreTexts;
import me.hazch.pvpclient.core.lang.LangText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.options.KeyBinding;

/**
 * Key codes as the game stores them (LWJGL 2 numbers; mouse buttons are negative): reading a new one, naming it
 * and applying it. In 1.8.9 a key reaches only one binding, so two bindings on the same key mean one of them stops
 * working; {@link #sharing} finds them to warn about it.
 */
public final class FeatureKeys {

	/** The code of a binding without a key. */
	public static final int NONE = 0;

	private static final int ESCAPE = 1;
	private static final int BACKSPACE = 14;
	private static final int DELETE = 211;
	/** The game stores a key that has no code as its character plus this. */
	private static final int CHARACTER_OFFSET = 256;
	/** The game stores a mouse button as its number plus this. */
	private static final int MOUSE_OFFSET = -100;
	private static final int LEFT_BUTTON = 0;
	/** The client switches Twitch off, so its bindings never get in the way. */
	private static final String STREAM_CATEGORY = "key.categories.stream";

	/** Resolved when asked, so they follow the game's language. */
	private static final Map<Integer, LangText> NAMES = Map.ofEntries(
		Map.entry(NONE, CoreTexts.KEY_NONE),
		Map.entry(29, CoreTexts.KEY_LEFT_CTRL),
		Map.entry(157, CoreTexts.KEY_RIGHT_CTRL),
		Map.entry(42, CoreTexts.KEY_LEFT_SHIFT),
		Map.entry(54, CoreTexts.KEY_RIGHT_SHIFT),
		Map.entry(56, CoreTexts.KEY_LEFT_ALT),
		Map.entry(184, CoreTexts.KEY_RIGHT_ALT),
		Map.entry(57, CoreTexts.KEY_SPACE),
		Map.entry(MOUSE_OFFSET, CoreTexts.KEY_LEFT_CLICK),
		Map.entry(MOUSE_OFFSET + 1, CoreTexts.KEY_RIGHT_CLICK),
		Map.entry(MOUSE_OFFSET + 2, CoreTexts.KEY_MIDDLE_CLICK));

	private FeatureKeys() {
	}

	/**
	 * What a key press means while choosing a key: the new code, {@link #NONE} to leave the binding without one
	 * (Delete or Backspace), or empty to keep what it had (Escape, or removing a required key).
	 */
	public static OptionalInt captured(char character, int key, boolean required) {
		if (key == ESCAPE) {
			return OptionalInt.empty();
		}
		if (key == DELETE || key == BACKSPACE) {
			return required ? OptionalInt.empty() : OptionalInt.of(NONE);
		}
		if (key != NONE) {
			return OptionalInt.of(key);
		}
		return character > 0 ? OptionalInt.of(character + CHARACTER_OFFSET) : OptionalInt.empty();
	}

	/** The same for a mouse button: the left one cancels, so that clicking elsewhere never binds it. */
	public static OptionalInt capturedButton(int button) {
		return button > LEFT_BUTTON ? OptionalInt.of(button + MOUSE_OFFSET) : OptionalInt.empty();
	}

	/** The names the client writes itself; empty for the keys the game names. */
	static Optional<String> fixedName(int code) {
		if (code < NONE && !NAMES.containsKey(code)) {
			return Optional.of(CoreTexts.KEY_MOUSE_BUTTON.format(code - MOUSE_OFFSET + 1));
		}
		LangText name = NAMES.get(code);
		return name == null ? Optional.empty() : Optional.of(name.get());
	}

	public static String name(int code) {
		return fixedName(code).orElseGet(() -> GameOptions.getKeyName(code));
	}

	/** The name of the key bound now, or {@code "-"} before the binding exists. */
	public static String name(KeyBinding binding) {
		return binding == null ? "-" : name(binding.getKeyCode());
	}

	/** The other bindings on the same key as {@code binding}. */
	public static List<KeyBinding> sharing(KeyBinding[] all, KeyBinding binding) {
		if (binding.getKeyCode() == NONE) {
			return List.of();
		}
		return Arrays.stream(all)
			.filter(other -> other != binding && other.getKeyCode() == binding.getKeyCode())
			.filter(other -> !STREAM_CATEGORY.equals(other.getCategory()))
			.toList();
	}

	/** Gives {@code binding} the new key at once and saves it with the game's options. Client thread only. */
	public static void rebind(Minecraft minecraft, KeyBinding binding, int code) {
		minecraft.options.setKeyCode(binding, code);
		KeyBinding.resetMapping();
		// The old key may be down: its release would no longer reach this binding.
		KeyBinding.releaseAll();
	}
}
