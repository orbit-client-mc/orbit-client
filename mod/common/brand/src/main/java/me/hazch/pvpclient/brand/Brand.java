package me.hazch.pvpclient.brand;

/** The client's public name, as players see it. */
public final class Brand {

	public static final String NAME = "Orbit client";

	/** Goes after the game version in the title screen's corner. */
	public static final String VERSION_SUFFIX = " · " + NAME;

	private Brand() {
	}

	/** The window and taskbar title, such as "Orbit client 1.8.9". */
	public static String windowTitle(String gameVersion) {
		return NAME + " " + gameVersion;
	}
}
