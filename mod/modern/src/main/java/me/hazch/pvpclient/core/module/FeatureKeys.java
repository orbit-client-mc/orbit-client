package me.hazch.pvpclient.core.module;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.mojang.blaze3d.platform.InputConstants;
import me.hazch.pvpclient.core.CoreTexts;
import me.hazch.pvpclient.core.lang.LangText;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * Keys as the game stores them (a keyboard key or a mouse button): reading a new one, naming it and
 * applying it. Two bindings on the same key may get in each other's way, so {@link #sharing} finds them to warn
 * about it.
 */
public final class FeatureKeys {

	/** The Controls category of every client binding. The game refuses to register a category twice: share this one. */
	public static final KeyMapping.Category CATEGORY =
		KeyMapping.Category.register(Identifier.fromNamespaceAndPath("pvpclient", "orbit"));

	/** Resolved when asked, so they follow the game's language. */
	private static final Map<InputConstants.Key, LangText> NAMES = Map.ofEntries(
		Map.entry(InputConstants.UNKNOWN, CoreTexts.KEY_NONE),
		Map.entry(keyboard(InputConstants.KEY_LCONTROL), CoreTexts.KEY_LEFT_CTRL),
		Map.entry(keyboard(InputConstants.KEY_RCONTROL), CoreTexts.KEY_RIGHT_CTRL),
		Map.entry(keyboard(InputConstants.KEY_LSHIFT), CoreTexts.KEY_LEFT_SHIFT),
		Map.entry(keyboard(InputConstants.KEY_RSHIFT), CoreTexts.KEY_RIGHT_SHIFT),
		Map.entry(keyboard(InputConstants.KEY_LALT), CoreTexts.KEY_LEFT_ALT),
		Map.entry(keyboard(InputConstants.KEY_RALT), CoreTexts.KEY_RIGHT_ALT),
		Map.entry(keyboard(InputConstants.KEY_SPACE), CoreTexts.KEY_SPACE),
		Map.entry(mouse(InputConstants.MOUSE_BUTTON_LEFT), CoreTexts.KEY_LEFT_CLICK),
		Map.entry(mouse(InputConstants.MOUSE_BUTTON_RIGHT), CoreTexts.KEY_RIGHT_CLICK),
		Map.entry(mouse(InputConstants.MOUSE_BUTTON_MIDDLE), CoreTexts.KEY_MIDDLE_CLICK));

	private FeatureKeys() {
	}

	/**
	 * What a key press means while choosing a key: the new key, {@link InputConstants#UNKNOWN} to leave the binding
	 * without one (Delete or Backspace), or empty to keep what it had (Escape, a key without a code, or removing a required key).
	 */
	public static Optional<InputConstants.Key> captured(int key, boolean required) {
		if (key == InputConstants.KEY_ESCAPE || key <= 0) {
			return Optional.empty();
		}
		if (key == InputConstants.KEY_DELETE || key == InputConstants.KEY_BACKSPACE) {
			return required ? Optional.empty() : Optional.of(InputConstants.UNKNOWN);
		}
		return Optional.of(keyboard(key));
	}

	/** The same for a mouse button: the left one cancels, so that clicking elsewhere never binds it. */
	public static Optional<InputConstants.Key> capturedButton(int button) {
		return button == InputConstants.MOUSE_BUTTON_LEFT ? Optional.empty() : Optional.of(mouse(button));
	}

	/** The names the client writes itself; empty for the keys the game names. */
	static Optional<String> fixedName(InputConstants.Key key) {
		LangText name = NAMES.get(key);
		if (name == null && key.getType() == InputConstants.Type.MOUSE) {
			return Optional.of(CoreTexts.KEY_MOUSE_BUTTON.format(key.getValue()));
		}
		return name == null ? Optional.empty() : Optional.of(name.get());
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
		return InputConstants.Type.KEYBOARD.getOrCreate(code);
	}

	private static InputConstants.Key mouse(int button) {
		return InputConstants.Type.MOUSE.getOrCreate(button);
	}
}
