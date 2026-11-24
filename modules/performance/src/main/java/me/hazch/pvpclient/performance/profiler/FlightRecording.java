package me.hazch.pvpclient.performance.profiler;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.ParseException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.function.Consumer;

import jdk.jfr.Configuration;
import jdk.jfr.FlightRecorder;
import jdk.jfr.FlightRecorderListener;
import jdk.jfr.Recording;
import jdk.jfr.RecordingState;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Records the JVM for a fixed time with Java Flight Recorder ("profile" settings: method samples,
 * allocations, GC, locks). The .jfr file shows which methods use the CPU and why, down to the line; open it
 * in JDK Mission Control or with {@code jfr print}.
 */
public final class FlightRecording {

	public static final Duration LENGTH = Duration.ofSeconds(30);

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Profiler");
	private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss");

	private static Recording current;

	private FlightRecording() {
	}

	public static synchronized boolean isRecording() {
		return current != null;
	}

	/**
	 * Starts a recording into {@code directory}; {@code onDone} receives the file path or an error message.
	 * Returns false if one is already running.
	 */
	public static synchronized boolean start(Path directory, Consumer<String> onDone) {
		if (current != null) {
			return false;
		}
		try {
			Files.createDirectories(directory);
			Path file = directory.resolve("pvpclient-" + LocalDateTime.now().format(FILE_TIME) + ".jfr");
			Recording recording = new Recording(Configuration.getConfiguration("profile"));
			recording.setName("PvPClient profile");
			recording.setToDisk(true);
			recording.setDestination(file);
			recording.setDuration(LENGTH);
			FlightRecorder.addListener(new DoneListener(recording, file, onDone));
			recording.start();
			current = recording;
			LOGGER.info("Recording {} for {} s", file, LENGTH.toSeconds());
			return true;
		} catch (IOException | ParseException | IllegalStateException | SecurityException e) {
			LOGGER.error("Could not start the flight recording", e);
			onDone.accept("Error: " + e.getMessage());
			return false;
		}
	}

	private static synchronized void finished(Recording recording) {
		if (current == recording) {
			current = null;
		}
	}

	private record DoneListener(Recording recording, Path file, Consumer<String> onDone) implements FlightRecorderListener {

		@Override
		public void recordingStateChanged(Recording changed) {
			RecordingState state = changed.getState();
			boolean ended = state == RecordingState.STOPPED || state == RecordingState.CLOSED;
			// The file may be written only when the recording closes; wait until it exists.
			if (changed != recording || !ended || !Files.isRegularFile(file)) {
				return;
			}
			FlightRecorder.removeListener(this);
			finished(recording);
			LOGGER.info("Recording saved to {}", file);
			onDone.accept(file.toString());
		}
	}
}
