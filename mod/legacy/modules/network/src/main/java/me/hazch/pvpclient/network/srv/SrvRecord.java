package me.hazch.pvpclient.network.srv;

import java.util.Optional;

/** Target of a {@code _minecraft._tcp} SRV record. */
public record SrvRecord(String host, int port) {

	private static final int MAX_PORT = 65_535;

	/** Parses the JNDI text form {@code "<priority> <weight> <port> <target>."}. */
	public static Optional<SrvRecord> parse(String value) {
		String[] fields = value.trim().split("\\s+");
		if (fields.length != 4) {
			return Optional.empty();
		}
		String host = fields[3].endsWith(".") ? fields[3].substring(0, fields[3].length() - 1) : fields[3];
		try {
			int port = Integer.parseInt(fields[2]);
			return port > 0 && port <= MAX_PORT && !host.isBlank()
				? Optional.of(new SrvRecord(host, port))
				: Optional.empty();
		} catch (NumberFormatException e) {
			return Optional.empty();
		}
	}
}
