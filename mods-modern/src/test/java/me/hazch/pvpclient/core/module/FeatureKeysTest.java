package me.hazch.pvpclient.core.module;

import static org.assertj.core.api.Assertions.assertThat;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.junit.jupiter.api.Test;

class FeatureKeysTest {

	private static final int ZOOM_KEY = InputConstants.KEY_C;

	private static InputConstants.Key keyboard(int code) {
		return InputConstants.Type.KEYSYM.getOrCreate(code);
	}

	private static InputConstants.Key mouse(int button) {
		return InputConstants.Type.MOUSE.getOrCreate(button);
	}

	@Test
	void aPressedKeyIsTheNewBinding() {
		assertThat(FeatureKeys.captured(ZOOM_KEY, 46, false)).hasValue(keyboard(ZOOM_KEY));
		assertThat(FeatureKeys.captured(InputConstants.KEY_LCONTROL, 29, true))
				.hasValue(keyboard(InputConstants.KEY_LCONTROL));
	}

	@Test
	void aKeyWithoutACodeIsStoredByItsScancodeAsTheGameDoes() {
		assertThat(FeatureKeys.captured(-1, 41, false))
				.hasValue(InputConstants.Type.SCANCODE.getOrCreate(41));
	}

	@Test
	void escapeCancelsAndDeleteRemovesTheKey() {
		assertThat(FeatureKeys.captured(InputConstants.KEY_ESCAPE, 1, false)).isEmpty();
		assertThat(FeatureKeys.captured(InputConstants.KEY_DELETE, 1, false)).hasValue(InputConstants.UNKNOWN);
		assertThat(FeatureKeys.captured(InputConstants.KEY_BACKSPACE, 1, false)).hasValue(InputConstants.UNKNOWN);
	}

	@Test
	void aRequiredKeyCannotBeRemoved() {
		assertThat(FeatureKeys.captured(InputConstants.KEY_DELETE, 1, true)).isEmpty();
		assertThat(FeatureKeys.captured(InputConstants.KEY_BACKSPACE, 1, true)).isEmpty();
	}

	@Test
	void mouseButtonsAreBoundExceptTheLeftOneWhichCancels() {
		assertThat(FeatureKeys.capturedButton(InputConstants.MOUSE_BUTTON_LEFT)).isEmpty();
		assertThat(FeatureKeys.capturedButton(InputConstants.MOUSE_BUTTON_RIGHT))
				.hasValue(mouse(InputConstants.MOUSE_BUTTON_RIGHT));
		assertThat(FeatureKeys.capturedButton(3)).hasValue(mouse(3));
	}

	@Test
	void namesAreShortAndInSpanish() {
		assertThat(FeatureKeys.fixedName(InputConstants.UNKNOWN)).hasValue("Sin tecla");
		assertThat(FeatureKeys.fixedName(keyboard(InputConstants.KEY_LALT))).hasValue("Alt izq.");
		assertThat(FeatureKeys.fixedName(keyboard(InputConstants.KEY_RSHIFT))).hasValue("Shift der.");
		assertThat(FeatureKeys.fixedName(mouse(InputConstants.MOUSE_BUTTON_RIGHT))).hasValue("Clic der.");
		assertThat(FeatureKeys.fixedName(mouse(3))).hasValue("Ratón 4");
		assertThat(FeatureKeys.fixedName(keyboard(ZOOM_KEY))).isEmpty();
	}

	@Test
	void findsTheOtherBindingsOnTheSameKey() {
		KeyMapping zoom = new KeyMapping("prueba.zoom", ZOOM_KEY, KeyMapping.Category.MISC);
		KeyMapping other = new KeyMapping("prueba.otra", ZOOM_KEY, KeyMapping.Category.GAMEPLAY);
		KeyMapping free = new KeyMapping("prueba.libre", InputConstants.KEY_LCONTROL, KeyMapping.Category.MISC);
		// Debug keys only work while F3 is held, so they never get in the way.
		KeyMapping debug = new KeyMapping("prueba.depuracion", ZOOM_KEY, KeyMapping.Category.DEBUG);
		KeyMapping[] all = {zoom, other, free, debug};

		assertThat(FeatureKeys.sharing(all, zoom)).containsExactly(other);
		assertThat(FeatureKeys.sharing(all, free)).isEmpty();
	}

	@Test
	void unboundKeysDoNotClashWithEachOther() {
		int none = InputConstants.UNKNOWN.getValue();
		KeyMapping first = new KeyMapping("prueba.primera", none, KeyMapping.Category.MISC);
		KeyMapping second = new KeyMapping("prueba.segunda", none, KeyMapping.Category.MISC);

		assertThat(FeatureKeys.sharing(new KeyMapping[] {first, second}, first)).isEmpty();
	}
}
