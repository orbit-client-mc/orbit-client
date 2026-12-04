package me.hazch.pvpclient.cosmetics;

import java.util.Map;

/**
 * Where released clients get the list and which keys may sign it. With either one empty nothing is downloaded. How
 * to change the list is in {@code docs/plan-cosmetics.md}.
 *
 * <p>Released clients keep these for good and refuse redirects, so the address must not change.
 */
final class PublishedBadges {

	/** The https folder holding {@code list.json} and {@code list.json.sig}, ending in {@code /}. */
	static final String ADDRESS = "https://enzoly.github.io/orbit-badges/v1/";

	/** Key name to the public key {@code BadgeSign keygen} printed. Never a private key. */
	static final Map<String, String> KEYS = Map.of("k1", "3NgbJAZ/U7yo4belt6Ly0FQRay/bkMDr2mSfiZaluZI=");

	private PublishedBadges() {
	}
}
