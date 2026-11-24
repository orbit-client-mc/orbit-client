package me.hazch.pvpclient.auth.account;

import me.hazch.pvpclient.auth.mixin.MinecraftAccessor;
import me.hazch.pvpclient.auth.msa.MinecraftSession;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Session;

/**
 * Swaps the running game's session on the client thread. 1.8.9 reads the session (name, UUID, token) each
 * time it joins a server, so the next connection uses the new account; no restart needed.
 */
public final class GameSessionTarget implements AccountManager.SessionTarget {

	/** Session type "mojang": 1.8.9 has no "msa" type and treats both the same for joining servers. */
	private static final String SESSION_TYPE = "mojang";

	private Session offline;

	@Override
	public void apply(MinecraftSession session) {
		Minecraft minecraft = Minecraft.getInstance();
		minecraft.executeTask(() -> {
			if (offline == null) {
				offline = minecraft.getSession();
			}
			swap(minecraft, new Session(session.username(), session.uuid(), session.accessToken(), SESSION_TYPE));
		});
	}

	@Override
	public void restoreOffline() {
		Minecraft minecraft = Minecraft.getInstance();
		minecraft.executeTask(() -> {
			if (offline != null) {
				swap(minecraft, offline);
			}
		});
	}

	private static void swap(Minecraft minecraft, Session session) {
		MinecraftAccessor accessor = (MinecraftAccessor) minecraft;
		accessor.pvpclient$setSession(session);
		accessor.pvpclient$profileProperties().clear();
	}
}
