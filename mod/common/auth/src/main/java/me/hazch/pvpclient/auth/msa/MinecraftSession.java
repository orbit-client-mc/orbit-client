package me.hazch.pvpclient.auth.msa;

import java.util.Objects;

/** A logged-in Minecraft account. {@link #toString()} never includes the token. */
public record MinecraftSession(String username, String uuid, String accessToken) {

	public MinecraftSession {
		Objects.requireNonNull(username, "username");
		Objects.requireNonNull(uuid, "uuid");
		Objects.requireNonNull(accessToken, "accessToken");
	}

	@Override
	public String toString() {
		return "MinecraftSession[username=" + username + ", uuid=" + uuid + ", accessToken=<redacted>]";
	}
}
