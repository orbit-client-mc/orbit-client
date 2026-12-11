package me.hazch.pvpclient.network.srv;

import java.util.Hashtable;
import java.util.Optional;

import javax.naming.NameNotFoundException;
import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;

import me.hazch.pvpclient.core.log.ThrottledLogger;
import org.apache.logging.log4j.LogManager;

/**
 * SRV lookup through the JDK's JNDI DNS provider.
 *
 * <p>Mojang's patchy library installs a JNDI factory builder that instantiates
 * {@code com.sun.jndi.dns.DnsContextFactory} reflectively. On Java 9+ that only works when the JVM runs with
 * {@code --add-exports=jdk.naming.dns/com.sun.jndi.dns=ALL-UNNAMED}; without it every lookup fails and vanilla
 * silently connects to port 25565 on the bare host. Unlike vanilla, failures here are logged.
 */
public final class JndiSrvLookup implements SrvLookup {

	private static final ThrottledLogger LOGGER = new ThrottledLogger(LogManager.getLogger("PvPClient/Network"));
	private static final String SRV_PREFIX = "_minecraft._tcp.";
	private static final String TIMEOUT_MILLIS = "2000";
	private static final String RETRIES = "1";

	@Override
	public Optional<SrvRecord> lookup(String host) {
		DirContext context = null;
		try {
			context = new InitialDirContext(environment());
			Attribute srv = context.getAttributes(SRV_PREFIX + host, new String[]{"SRV"}).get("SRV");
			return srv == null ? Optional.empty() : SrvRecord.parse(srv.get().toString());
		} catch (NameNotFoundException e) {
			return Optional.empty();
		} catch (NamingException | RuntimeException e) {
			LOGGER.warn("srv", "SRV lookup for {} failed (is the JVM missing --add-exports=jdk.naming.dns/com.sun.jndi.dns=ALL-UNNAMED?): {}", host, e.toString());
			return Optional.empty();
		} finally {
			closeQuietly(context);
		}
	}

	private static Hashtable<String, String> environment() {
		Hashtable<String, String> env = new Hashtable<>();
		env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
		env.put("java.naming.provider.url", "dns:");
		env.put("com.sun.jndi.dns.timeout.initial", TIMEOUT_MILLIS);
		env.put("com.sun.jndi.dns.timeout.retries", RETRIES);
		return env;
	}

	private static void closeQuietly(DirContext context) {
		if (context == null) {
			return;
		}
		try {
			context.close();
		} catch (NamingException e) {
			LOGGER.warn("srv-close", "Could not close DNS context: {}", e.toString());
		}
	}
}
