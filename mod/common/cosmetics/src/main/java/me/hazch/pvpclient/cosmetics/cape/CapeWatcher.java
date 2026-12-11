package me.hazch.pvpclient.cosmetics.cape;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;

/**
 * Keeps the cape in step with the folder and the framing: looks at the folder once a second, or at once when the
 * framing changes, and decodes in the background. The cape shown stays until the next one is ready. {@link #tick} is
 * called from one thread and hands it what to do.
 */
public final class CapeWatcher {

	private static final long LOOK_EVERY_MILLIS = 1000;

	/** What the cape is made from. */
	private record Candidate(CapeSource source, CapeFraming framing) {
	}

	/** What the last look found, and during which stretch of being turned on. */
	private record Seen(int generation, Candidate candidate) {
	}

	private record Result(int generation, CapeUpdate update) {
	}

	private final Path folder;
	private final Executor background;
	private final LongSupplier clockMillis;
	private final AtomicBoolean isLooking = new AtomicBoolean();
	private final AtomicReference<Result> ready = new AtomicReference<>();

	private volatile Seen seen = new Seen(0, null);
	/** Grows each time it is turned off, so that work started before is thrown away. */
	private int generation;
	private boolean wasEnabled;
	private boolean isShowing;
	private long lastLook = Long.MIN_VALUE / 2;
	private CapeFraming lastFraming;

	public CapeWatcher(Path folder, Executor background, LongSupplier clockMillis) {
		this.folder = Objects.requireNonNull(folder, "folder");
		this.background = Objects.requireNonNull(background, "background");
		this.clockMillis = Objects.requireNonNull(clockMillis, "clockMillis");
	}

	/** The file the last look found, for the editor to show. */
	public Optional<CapeSource> source() {
		return Optional.ofNullable(seen.candidate()).map(Candidate::source);
	}

	public Optional<CapeUpdate> tick(boolean enabled, CapeFraming framing) {
		if (!enabled) {
			return turnedOff();
		}
		wasEnabled = true;
		Result result = ready.getAndSet(null);
		if (result != null && result.generation() == generation) {
			isShowing = result.update() instanceof CapeUpdate.Loaded;
			return Optional.of(result.update());
		}
		long now = clockMillis.getAsLong();
		boolean isDue = now - lastLook >= LOOK_EVERY_MILLIS || !framing.equals(lastFraming);
		if (isDue && isLooking.compareAndSet(false, true)) {
			lastLook = now;
			lastFraming = framing;
			int current = generation;
			background.execute(() -> look(current, framing));
		}
		return Optional.empty();
	}

	private Optional<CapeUpdate> turnedOff() {
		// Also drops a decoded image nobody is going to take.
		ready.set(null);
		if (wasEnabled) {
			wasEnabled = false;
			generation++;
		}
		if (!isShowing) {
			return Optional.empty();
		}
		isShowing = false;
		return Optional.of(new CapeUpdate.Cleared());
	}

	private void look(int current, CapeFraming framing) {
		try {
			Candidate found = find(framing);
			Seen last = seen;
			Candidate before = last.generation() == current ? last.candidate() : null;
			if (Objects.equals(found, before)) {
				return;
			}
			seen = new Seen(current, found);
			ready.set(new Result(current, found == null ? new CapeUpdate.Cleared() : load(found)));
		} finally {
			isLooking.set(false);
		}
	}

	private static CapeUpdate load(Candidate candidate) {
		Path file = candidate.source().file();
		try {
			return new CapeUpdate.Loaded(CapeImageReader.read(file, candidate.framing()));
		} catch (CapeRejectedException e) {
			return new CapeUpdate.Failed(String.valueOf(file.getFileName()), e.getMessage(), e);
		}
	}

	private Candidate find(CapeFraming framing) {
		Optional<Path> chosen = CapeFolder.chosen(folder);
		if (chosen.isEmpty()) {
			return null;
		}
		try {
			BasicFileAttributes attributes = Files.readAttributes(chosen.get(), BasicFileAttributes.class);
			return new Candidate(
				new CapeSource(chosen.get(), attributes.size(), attributes.lastModifiedTime().toMillis()), framing);
		} catch (IOException e) {
			// Removed or replaced while looking: the next look sees how it ended up.
			return null;
		}
	}
}
