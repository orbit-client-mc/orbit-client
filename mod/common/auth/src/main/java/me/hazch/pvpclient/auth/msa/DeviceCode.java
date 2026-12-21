package me.hazch.pvpclient.auth.msa;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** What the player must do to approve the login: open {@link #linkUri()} (code pre-filled) and confirm. */
public record DeviceCode(String deviceCode, String userCode, URI verificationUri, int expiresInSeconds, int intervalSeconds) {

	public URI linkUri() {
		return URI.create("https://www.microsoft.com/link?otc=" + URLEncoder.encode(userCode, StandardCharsets.UTF_8));
	}

	@Override
	public String toString() {
		return "DeviceCode[userCode=" + userCode + ", verificationUri=" + verificationUri + "]";
	}
}
