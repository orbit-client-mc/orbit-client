package me.hazch.pvpclient.core.profile;

import java.util.Objects;

import com.google.gson.JsonObject;

/**
 * What an inactive profile holds: the sections of {@code pvpclient.json} and the elements of
 * {@code pvpclient-hud.json}. Neither object is changed once it is in a snapshot.
 */
record ProfileSnapshot(JsonObject config, JsonObject hud) {

	ProfileSnapshot {
		Objects.requireNonNull(config, "config");
		Objects.requireNonNull(hud, "hud");
	}
}
