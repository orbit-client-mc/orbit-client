package me.hazch.pvpclient.apollo;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;

public final class ApolloOptions {

	/** The overall switch; Apollo still only acts on the servers the player adds. */
	public static final Option.Bool ENABLED = Option.bool("apollo", "enabled", true);

	public static final List<Option<?>> ALL = List.of(ENABLED);

	private ApolloOptions() {
	}
}
