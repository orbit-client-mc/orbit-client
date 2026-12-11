package me.hazch.pvpclient.auth.msa;

import java.net.URI;
import java.util.Objects;

/** Every URL of the Microsoft to Minecraft login chain; tests point them at a local server. */
public record MsaEndpoints(URI deviceCode, URI token, URI xboxLive, URI xsts, URI minecraftLogin, URI profile) {

	public static final MsaEndpoints PRODUCTION = new MsaEndpoints(
		URI.create("https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode"),
		URI.create("https://login.microsoftonline.com/consumers/oauth2/v2.0/token"),
		URI.create("https://user.auth.xboxlive.com/user/authenticate"),
		URI.create("https://xsts.auth.xboxlive.com/xsts/authorize"),
		URI.create("https://api.minecraftservices.com/authentication/login_with_xbox"),
		URI.create("https://api.minecraftservices.com/minecraft/profile")
	);

	public MsaEndpoints {
		Objects.requireNonNull(deviceCode, "deviceCode");
		Objects.requireNonNull(token, "token");
		Objects.requireNonNull(xboxLive, "xboxLive");
		Objects.requireNonNull(xsts, "xsts");
		Objects.requireNonNull(minecraftLogin, "minecraftLogin");
		Objects.requireNonNull(profile, "profile");
	}
}
