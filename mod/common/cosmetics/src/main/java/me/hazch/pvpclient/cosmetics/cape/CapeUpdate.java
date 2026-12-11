package me.hazch.pvpclient.cosmetics.cape;

/** What the {@link CapeWatcher} asks the render thread to do. */
public sealed interface CapeUpdate {

	record Loaded(CapeImage image) implements CapeUpdate {
	}

	/** No custom cape any more. */
	record Cleared() implements CapeUpdate {
	}

	/** The file cannot be used, so there is no custom cape. {@code reason} is for the player. */
	record Failed(String fileName, String reason, Throwable cause) implements CapeUpdate {
	}
}
