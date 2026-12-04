package me.hazch.pvpclient.cosmetics.fetch;

import java.io.IOException;

/** Where the signed list comes from. */
@FunctionalInterface
public interface BadgeSource {

	SignedList fetch() throws IOException;
}
