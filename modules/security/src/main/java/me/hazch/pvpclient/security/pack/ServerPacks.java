package me.hazch.pvpclient.security.pack;

import java.io.File;
import java.net.Proxy;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.common.util.concurrent.SettableFuture;
import me.hazch.pvpclient.security.SecurityLog;
import net.minecraft.util.ProgressListener;

/**
 * Adapter between vanilla's resource pack flow (Guava futures, {@link ProgressListener}) and
 * {@link ServerPackDownloader}. Kept outside the mixin package so the mixin can call it.
 */
public final class ServerPacks {

	private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "PvPClient Pack Downloader");
		thread.setDaemon(true);
		return thread;
	});
	private static final ServerPackDownloader DOWNLOADER = new ServerPackDownloader(EXECUTOR);

	private ServerPacks() {
	}

	public static ListenableFuture<Object> download(File file, String url, String hash, int maxBytes, ProgressListener listener, Proxy proxy) {
		SettableFuture<Object> result = SettableFuture.create();
		URI uri;
		try {
			uri = new URI(url);
		} catch (URISyntaxException e) {
			SecurityLog.rejected("resource-pack", "malformed resource pack URL");
			result.setException(e);
			return result;
		}
		DOWNLOADER.download(uri, file.toPath(), ServerPackDownloader.expectedSha1(hash), maxBytes, progressOf(listener), proxy, result::isCancelled)
			.whenComplete((ignored, error) -> {
				if (error == null) {
					result.set(null);
				} else {
					Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
					SecurityLog.rejected("resource-pack", "server resource pack download failed: {}", cause.getMessage());
					result.setException(cause);
				}
			});
		return result;
	}

	private static ServerPackDownloader.Progress progressOf(ProgressListener listener) {
		if (listener == null) {
			return new ServerPackDownloader.Progress() {
			};
		}
		return new ServerPackDownloader.Progress() {
			@Override
			public void title(String title) {
				listener.updateTitle(title);
			}

			@Override
			public void stage(String stage) {
				listener.progressStage(stage);
			}

			@Override
			public void percent(int percent) {
				listener.progressStagePercentage(percent);
			}

			@Override
			public void done() {
				listener.setDone();
			}
		};
	}
}
