package me.hazch.pvpclient.performance.pack;

import java.io.File;
import java.util.Arrays;
import java.util.Comparator;
import java.util.StringJoiner;
import java.util.concurrent.TimeUnit;

/**
 * Notices packs copied into (or removed from) the resource pack folder while its screen is open. The folder's top level is
 * listed at most every {@link #INTERVAL_NANOS} (names, sizes and modification times, a few files, well under a millisecond);
 * a change is reported once the listing has stayed the same for one interval, so a pack still being copied, whose size and
 * time keep changing, is not opened half written.
 */
public final class PackFolderWatch {

	static final long INTERVAL_NANOS = TimeUnit.MILLISECONDS.toNanos(750);

	private final File folder;
	private String applied;
	private String seen;
	private long nextPoll;

	public PackFolderWatch(File folder, long now) {
		this.folder = folder;
		this.applied = listing(folder);
		this.seen = applied;
		this.nextPoll = now + INTERVAL_NANOS;
	}

	/** Whether the folder changed since the last reported change and has now stopped changing. */
	public boolean poll(long now) {
		if (now - nextPoll < 0) {
			return false;
		}
		nextPoll = now + INTERVAL_NANOS;
		String current = listing(folder);
		boolean settled = current.equals(seen);
		seen = current;
		if (!settled || current.equals(applied)) {
			return false;
		}
		applied = current;
		return true;
	}

	static String listing(File folder) {
		File[] files = folder.listFiles();
		if (files == null) {
			return "";
		}
		Arrays.sort(files, Comparator.comparing(File::getName));
		StringJoiner listing = new StringJoiner("\n");
		for (File file : files) {
			listing.add(file.getName() + '|' + file.isDirectory() + '|' + file.length() + '|' + file.lastModified());
		}
		return listing.toString();
	}
}
