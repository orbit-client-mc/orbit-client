package me.hazch.pvpclient.network.srv;

import java.util.Optional;

/** Looks up the {@code _minecraft._tcp.<host>} SRV record. Strategy seam so the resolver is testable offline. */
@FunctionalInterface
public interface SrvLookup {

	Optional<SrvRecord> lookup(String host);
}
