package me.hazch.pvpclient.cosmetics.cape.link;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;

import me.hazch.pvpclient.cosmetics.cape.CapeRejectedException;

/**
 * Which addresses a cape may be downloaded from: well-known image sites, over https. Hosts are compared whole, never
 * by how they end, and every address the client is led to, by a redirect or by a page, must pass as well.
 */
public final class LinkRules {

	public static final int MAX_LINK_LENGTH = 2048;
	/** What to tell the player is accepted. */
	public static final String SITES = "Tenor, Giphy, Imgur (i.imgur.com) y Pinterest (i.pinimg.com)";

	public static final LinkRules TRUSTED = new LinkRules("https", 443, false,
		Set.of("tenor.com", "www.tenor.com", "giphy.com", "www.giphy.com"),
		Set.of("media.tenor.com", "media1.tenor.com", "c.tenor.com", "media.giphy.com", "media0.giphy.com",
			"media1.giphy.com", "media2.giphy.com", "media3.giphy.com", "media4.giphy.com", "i.giphy.com",
			"i.imgur.com", "i.pinimg.com"));

	private final String scheme;
	private final int defaultPort;
	private final boolean isAnyPortAllowed;
	/** Sites whose pages name their image. */
	private final Set<String> pageHosts;
	/** Sites that serve the images themselves. */
	private final Set<String> mediaHosts;

	private LinkRules(String scheme, int defaultPort, boolean isAnyPortAllowed, Set<String> pageHosts,
			Set<String> mediaHosts) {
		this.scheme = scheme;
		this.defaultPort = defaultPort;
		this.isAnyPortAllowed = isAnyPortAllowed;
		this.pageHosts = pageHosts;
		this.mediaHosts = mediaHosts;
	}

	/** Plain http on any port, for tests against a local server. */
	static LinkRules forTests(Set<String> pageHosts, Set<String> mediaHosts) {
		return new LinkRules("http", 80, true, pageHosts, mediaHosts);
	}

	/** The address a player pasted, checked. */
	public URI parse(String link) throws CapeRejectedException {
		String text = link == null ? "" : link.strip();
		if (text.isEmpty() || text.length() > MAX_LINK_LENGTH) {
			throw new CapeRejectedException("eso no es un enlace");
		}
		try {
			URI address = require(new URI(text));
			String path = address.getRawPath();
			// Imgur shows a "gifv" as a video in a page; the same name ending in gif is the animation.
			if (address.getHost().equalsIgnoreCase("i.imgur.com") && path.endsWith(".gifv")) {
				return require(URI.create(scheme + "://i.imgur.com" + path.substring(0, path.length() - 1)));
			}
			return address;
		} catch (URISyntaxException e) {
			// Without the cause: it quotes the text, whatever was on the clipboard, and it would go to the log.
			throw new CapeRejectedException("eso no es un enlace");
		}
	}

	/** {@code address} if it may be asked for. */
	URI require(URI address) throws CapeRejectedException {
		String host = address.getHost();
		if (host == null || !scheme.equalsIgnoreCase(address.getScheme())) {
			throw new CapeRejectedException("el enlace debe empezar por " + scheme + "://");
		}
		boolean isPortAllowed = isAnyPortAllowed || address.getPort() == -1 || address.getPort() == defaultPort;
		// A name before the host ("https://tenor.com@other.net") is only ever there to mislead.
		if (address.getRawUserInfo() != null || !isPortAllowed || !(isPage(address) || isMedia(address))) {
			throw new CapeRejectedException("ese sitio no está en la lista: " + SITES);
		}
		return address;
	}

	boolean isPage(URI address) {
		return isOn(address, pageHosts);
	}

	boolean isMedia(URI address) {
		return isOn(address, mediaHosts);
	}

	private static boolean isOn(URI address, Set<String> hosts) {
		return address.getHost() != null && hosts.contains(address.getHost().toLowerCase(Locale.ROOT));
	}
}
