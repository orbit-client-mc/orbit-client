package me.hazch.pvpclient.visual.shaderpack.settings;

import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption;

/** One cell of a pack's settings screen, in the order the pack lays them out. */
public sealed interface SettingsCell {

	/** An option the player can change (or, if the pack declares it badly, only look at). */
	record Setting(ShaderOption option) implements SettingsCell {
	}

	/** A button that opens the screen called {@code screen}. */
	record Link(String screen) implements SettingsCell {
	}

	/** The selector of the pack's profiles. */
	record ProfileSelector() implements SettingsCell {
	}

	/** A gap. */
	record Blank() implements SettingsCell {
	}
}
