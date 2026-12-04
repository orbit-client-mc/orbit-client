package me.hazch.pvpclient.cosmetics.fetch;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

import me.hazch.pvpclient.cosmetics.list.TrustedKeys;

/**
 * Which list this run uses. Normally the published one, cached on disk. In a development environment only, a local
 * folder with {@code list.json}, {@code list.json.sig} and its own public key can take its place, without a cache.
 *
 * @param source empty when there is nothing to ask for
 */
public record BadgeSetup(Optional<BadgeSource> source, TrustedKeys keys, Optional<BadgeCache> cache) {

	static final String DEV_KEY_FILE = "dev-key.pub";
	private static final String DEV_KEY_NAME = "dev";
	/** Far more than a base64 key needs. */
	private static final int MAX_DEV_KEY_BYTES = 256;

	public static BadgeSetup choose(boolean isDevelopment, String devFolder, String publishedAddress,
			Map<String, String> publishedKeys, Path cacheFolder) {
		if (isDevelopment && devFolder != null && !devFolder.isBlank()) {
			return local(Path.of(devFolder));
		}
		TrustedKeys keys = TrustedKeys.of(publishedKeys);
		if (publishedAddress.isBlank() || keys.isEmpty()) {
			return off(keys);
		}
		return new BadgeSetup(Optional.of(new BadgeDownloader(URI.create(publishedAddress))), keys,
			Optional.of(new BadgeCache(cacheFolder)));
	}

	private static BadgeSetup local(Path folder) {
		Path keyFile = folder.resolve(DEV_KEY_FILE);
		try {
			if (!Files.isRegularFile(keyFile) || Files.size(keyFile) > MAX_DEV_KEY_BYTES) {
				return off(TrustedKeys.of(Map.of()));
			}
			TrustedKeys keys = TrustedKeys.of(Map.of(DEV_KEY_NAME, Files.readString(keyFile).trim()));
			BadgeSource files = () -> Bounded.readFiles(folder.resolve(Bounded.LIST_NAME),
				folder.resolve(Bounded.SIGNATURE_NAME));
			return new BadgeSetup(Optional.of(files), keys, Optional.empty());
		} catch (IOException | IllegalArgumentException e) {
			return off(TrustedKeys.of(Map.of()));
		}
	}

	private static BadgeSetup off(TrustedKeys keys) {
		return new BadgeSetup(Optional.empty(), keys, Optional.empty());
	}
}
