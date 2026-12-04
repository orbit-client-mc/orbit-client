package me.hazch.pvpclient.core.module;

import static org.assertj.core.api.Assertions.assertThat;

import net.minecraft.client.options.KeyBinding;
import org.junit.jupiter.api.Test;

class FeatureKeysTest {

	private static final int ESCAPE = 1;
	private static final int BACKSPACE = 14;
	private static final int LEFT_CONTROL = 29;
	private static final int DELETE = 211;
	private static final int ZOOM_KEY = 46;

	@Test
	void aPressedKeyIsTheNewBinding() {
		assertThat(FeatureKeys.captured('c', ZOOM_KEY, false)).hasValue(ZOOM_KEY);
		assertThat(FeatureKeys.captured((char) 0, LEFT_CONTROL, true)).hasValue(LEFT_CONTROL);
	}

	@Test
	void aKeyWithoutACodeIsStoredByItsCharacterAsTheGameDoes() {
		assertThat(FeatureKeys.captured('ñ', 0, false)).hasValue('ñ' + 256);
		assertThat(FeatureKeys.captured((char) 0, 0, false)).isEmpty();
	}

	@Test
	void escapeCancelsAndDeleteRemovesTheKey() {
		assertThat(FeatureKeys.captured((char) 0, ESCAPE, false)).isEmpty();
		assertThat(FeatureKeys.captured((char) 0, DELETE, false)).hasValue(FeatureKeys.NONE);
		assertThat(FeatureKeys.captured('\b', BACKSPACE, false)).hasValue(FeatureKeys.NONE);
	}

	@Test
	void aRequiredKeyCannotBeRemoved() {
		assertThat(FeatureKeys.captured((char) 0, DELETE, true)).isEmpty();
		assertThat(FeatureKeys.captured('\b', BACKSPACE, true)).isEmpty();
	}

	@Test
	void mouseButtonsAreBoundExceptTheLeftOneWhichCancels() {
		assertThat(FeatureKeys.capturedButton(0)).isEmpty();
		assertThat(FeatureKeys.capturedButton(1)).hasValue(-99);
		assertThat(FeatureKeys.capturedButton(3)).hasValue(-97);
	}

	@Test
	void namesAreShortAndInSpanish() {
		assertThat(FeatureKeys.fixedName(0)).hasValue("Sin tecla");
		assertThat(FeatureKeys.fixedName(56)).hasValue("Alt izq.");
		assertThat(FeatureKeys.fixedName(54)).hasValue("Shift der.");
		assertThat(FeatureKeys.fixedName(-99)).hasValue("Clic der.");
		assertThat(FeatureKeys.fixedName(-97)).hasValue("Ratón 4");
		assertThat(FeatureKeys.fixedName(ZOOM_KEY)).isEmpty();
	}

	@Test
	void findsTheOtherBindingsOnTheSameKey() {
		KeyBinding zoom = new KeyBinding("Zoom", ZOOM_KEY, "Orbit client");
		KeyBinding other = new KeyBinding("Otra", ZOOM_KEY, "key.categories.misc");
		KeyBinding free = new KeyBinding("Libre", LEFT_CONTROL, "key.categories.misc");
		// Twitch is switched off by the client, so its keys never get in the way.
		KeyBinding stream = new KeyBinding("key.streamStartStop", ZOOM_KEY, "key.categories.stream");
		KeyBinding[] all = {zoom, other, free, stream};

		assertThat(FeatureKeys.sharing(all, zoom)).containsExactly(other);
		assertThat(FeatureKeys.sharing(all, free)).isEmpty();
	}

	@Test
	void unboundKeysDoNotClashWithEachOther() {
		KeyBinding first = new KeyBinding("Primera", FeatureKeys.NONE, "Orbit client");
		KeyBinding second = new KeyBinding("Segunda", FeatureKeys.NONE, "Orbit client");

		assertThat(FeatureKeys.sharing(new KeyBinding[] {first, second}, first)).isEmpty();
	}
}
