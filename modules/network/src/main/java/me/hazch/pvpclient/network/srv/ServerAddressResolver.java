package me.hazch.pvpclient.network.srv;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Replacement for vanilla {@code ServerAddress.parseAddress}: resolves the SRV record of a host typed
 * without a port and returns {@code {host, port}} in the same shape vanilla expects.
 */
public final class ServerAddressResolver {

	public static final int DEFAULT_PORT = 25_565;

	private static final Pattern IPV4 = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}");

	private final SrvLookup lookup;

	public ServerAddressResolver(SrvLookup lookup) {
		this.lookup = Objects.requireNonNull(lookup, "lookup");
	}

	public String[] resolve(String address) {
		if (isLiteral(address)) {
			return defaultFor(address);
		}
		return lookup.lookup(address)
			.map(record -> new String[]{record.host(), Integer.toString(record.port())})
			.orElseGet(() -> defaultFor(address));
	}

	/** IP literals and localhost never have SRV records; skipping them avoids a DNS round-trip per ping. */
	private static boolean isLiteral(String address) {
		return address.equalsIgnoreCase("localhost") || address.indexOf(':') >= 0 || IPV4.matcher(address).matches();
	}

	private static String[] defaultFor(String address) {
		return new String[]{address, Integer.toString(DEFAULT_PORT)};
	}
}
