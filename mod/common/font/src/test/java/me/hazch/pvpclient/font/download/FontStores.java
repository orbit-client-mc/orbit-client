package me.hazch.pvpclient.font.download;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.Executor;

/** Makes stores whose downloads the test runs itself. */
public final class FontStores {

	/** What a test serves instead of the network. */
	public interface Fetch {
		byte[] get(RemoteFont font) throws IOException;
	}

	private FontStores() {
	}

	public static FontStore of(Path folder, Fetch fetch, Executor executor) {
		return new FontStore(folder, fetch::get, executor);
	}
}
