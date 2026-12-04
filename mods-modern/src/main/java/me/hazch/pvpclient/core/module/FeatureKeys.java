package me.hazch.pvpclient.core.module;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;

/**
 * Keys as the game stores them (a keyboard key, a scancode or a mouse button): reading a new one, naming it and
 * applying it. Two bindings on the same key may get in each other's way, so {@link #sharing} finds them to warn
 * about it.
 */
public final class FeatureKeys {

	private static final String MOUSE_PREFIX = "Ratón ";

	private static final Map<InputConstants.Key, String> NAMES = Map.ofEntries(
		Map.entry(InputConstants.UNKNOWN, "Sin tecla"),
		Map.entry(keyboard(InputConstants.KEY_LCONTROL), "Ctrl izq."),
		Map.entry(keyboard(InputConstants.KEY_RCONTROL), "Ctrl der."),
		Map.entry(keyboard(InputConstants.KEY_LSHIFT), "Shift izq."),
		Map.entry(keyboard(InputConstants.KEY_RSHIFT), "Shift der."),
		Map.entry(keyboard(InputConstants.KEY_LALT), "Alt izq."),
		Map.entry(keyboard(InputConstants.KEY_RALT), "Alt der."),
		Map.entry(keyboard(InputConstants.KEY_SPACE), "Espacio"),
		Map.entry(mouse(InputConstants.MOUSE_BUTTON_LEFT), "Clic izq."),
		Map.entry(mouse(InputConstants.MOUSE_BUTTON_RIGHT), "Clic der."),
		Map.entry(mouse(InputConstants.MOUSE_BUTTON_MIDDLE), "Clic central"));

	private FeatureKeys() {
	}

	/**
	 * What a key press means while choosing a key: the new key, {@link InputConstants#UNKNOWN} to leave the binding
	 * without one (Delete or Backspace), or empty to keep what it had (Escape, or removing a required key).
	 */
	public static Optional<InputConstants.Key> captured(int key, int scancode, boolean required) {
		if (key == InputConstants.KEY_ESCAPE) {
			return Optional.empty();
		}
		if (key == InputConstants.KEY_DELETE || key == InputConstants.KEY_BACKSPACE) {
			return required ? Optional.empty() : Optional.of(InputConstants.UNKNOWN);
		}
		return Optional.of(InputConstants.getKey(new KeyEvent(key, scancode, 0)));
	}

	/** The same for a mouse button: the left one cancels, so that clicking elsewhere never binds it. */
	public static Optional<InputConstants.Key> capturedButton(int button) {
		return button == InputConstants.MOUSE_BUTTON_LEFT ? Optional.empty() : Optional.of(mouse(button));
	}

	/** The names the client writes itself; empty for the keys the game names. */
	static Optional<String> fixedName(InputConstants.Key key) {
		String name = NAMES.get(key);
		if (name == null && key.getType() == InputConstants.Type.MOUSE) {
			return Optional.of(MOUSE_PREFIX + (key.getValue() + 1));
		}
		return Optional.ofNullable(name);
	}

	public static String name(InputConstants.Key key) {
		return fixedName(key).orElseGet(() -> key.getDisplayName().getString());
	}

	/** The name of the key bound now, or {@code "-"} before the binding exists. */
	public static String name(KeyMapping binding) {
		return binding == null ? "-" : name(KeyMappingHelper.getBoundKeyOf(binding));
	}

	/** The other bindings on the same key as {@code binding}; debug ones only work with F3 held. */
	public static List<KeyMapping> sharing(KeyMapping[] all, KeyMapping binding) {
		if (binding.isUnbound()) {
			return List.of();
		}
		return Arrays.stream(all)
			.filter(other -> other != binding && other.same(binding))
			.filter(other -> other.getCategory() != KeyMapping.Category.DEBUG)
			.toList();
	}

	/** Gives {@code binding} the new key at once and saves it with the game's options. Client thread only. */
	public static void rebind(Minecraft minecraft, KeyMapping binding, InputConstants.Key key) {
		binding.setKey(key);
		KeyMapping.resetMapping();
		// The old key may be down: its release would no longer reach this binding.
		KeyMapping.releaseAll();
		minecraft.options.save();
	}

	private static InputConstants.Key keyboard(int code) {
		return InputConstants.Type.KEYSYM.getOrCreate(code);
	}

	private static InputConstants.Key mouse(int button) {
		return InputConstants.Type.MOUSE.getOrCreate(button);
	}
}
