package me.hazch.pvpclient.gui.screen;

import com.mojang.blaze3d.platform.InputConstants;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrintableKeyTest {

	@Test
	void keysThatTypeACharacterDoNotCloseTheMenu() {
		int[] typing = {InputConstants.KEY_A, InputConstants.KEY_K, InputConstants.KEY_9, InputConstants.KEY_0,
			InputConstants.KEY_SPACE, InputConstants.KEY_MINUS, InputConstants.KEY_GRAVE, InputConstants.KEY_SLASH};
		for (int key : typing) {
			assertTrue(ModulesScreen.isPrintableKey(key), "key " + key);
		}
	}

	@Test
	void theOtherKeysCanCloseTheMenu() {
		int[] other = {InputConstants.KEY_RSHIFT, InputConstants.KEY_F1, InputConstants.KEY_HOME,
			InputConstants.KEY_RETURN, InputConstants.KEY_ESCAPE, InputConstants.KEY_BACKSPACE, InputConstants.KEY_TAB,
			InputConstants.KEY_CAPSLOCK};
		for (int key : other) {
			assertFalse(ModulesScreen.isPrintableKey(key), "key " + key);
		}
	}
}
