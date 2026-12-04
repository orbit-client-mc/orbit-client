package me.hazch.pvpclient.visual.post;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import me.hazch.pvpclient.visual.shaderpack.pipeline.HookTimes;
import me.hazch.pvpclient.visual.shaderpack.pipeline.StageTimes;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;

/**
 * How long the GPU spends on each stage of a frame drawn with a shader pack, and how long the render thread spends issuing it,
 * logged every few seconds. A stage that is long on the CPU and short on the GPU is limited by the CPU (driver calls, uniforms,
 * framebuffer switches), the other way round by the GPU. Off unless the game runs with {@code -Dpvpclient.gputimers=true}, and then
 * costs one GPU timestamp and one clock read per mark.
 *
 * <p>A mark ({@link #mark}) asks the GPU to record the time when it reaches that point of the frame; a stage is the time up to the
 * next mark (see {@link StageTimes}). Results are read only once the GPU has passed the next frame's first mark, a frame or
 * more later, so reading never makes the CPU wait for the GPU, which would change what is being measured.
 *
 * <p>Render thread only. Anything that goes wrong turns the timers off, with one line in the log; the pack is not affected.
 */
final class GpuTimers {

	static final boolean ENABLED = Boolean.getBoolean("pvpclient.gputimers");

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Visual");
	private static final long WINDOW_NANOS = 5_000_000_000L;
	/** Frames kept while their results are not ready; the GPU is a few frames behind the CPU at most. */
	private static final int MAX_PENDING_FRAMES = 8;
	private static final int TOP_STAGES = 14;

	/** The marks of one frame: where they were made, the GPU query holding the time of each, and the render thread's clock at each. */
	private static final class Frame {
		final List<String> labels = new ArrayList<>();
		final List<Integer> queries = new ArrayList<>();
		final List<Long> cpuStamps = new ArrayList<>();
	}

	private static final Deque<Frame> PENDING = new ArrayDeque<>();
	private static final Deque<Integer> FREE_QUERIES = new ArrayDeque<>();
	private static final StageTimes TIMES = new StageTimes();
	private static final HookTimes HOOKS = new HookTimes();
	private static int windowFrames;
	private static Frame current;
	private static boolean checked;
	private static boolean disabled;
	private static long windowStart;

	private GpuTimers() {
	}

	/** A new frame starts here: the previous one is finished, and any frame the GPU has finished is added to the average. */
	static void beginFrame() {
		if (!ENABLED || unusable()) {
			return;
		}
		try {
			windowFrames++;
			if (current != null) {
				PENDING.addLast(current);
			}
			current = new Frame();
			collectFinished();
			dropStale();
			logWindow();
		} catch (RuntimeException e) {
			turnOff(e);
		}
	}

	/** The GPU starts on {@code label} here, until the next mark. Does nothing outside a frame. */
	static void mark(String label) {
		if (!ENABLED || disabled || current == null) {
			return;
		}
		try {
			int query = FREE_QUERIES.isEmpty() ? GL15.glGenQueries() : FREE_QUERIES.removeFirst();
			GL33.glQueryCounter(query, GL33.GL_TIMESTAMP);
			current.labels.add(label);
			current.queries.add(query);
			current.cpuStamps.add(System.nanoTime());
		} catch (RuntimeException e) {
			turnOff(e);
		}
	}

	/** The clock to pass to {@link #hookEnd} when the pack's code inside the game's drawing starts; 0 and free when the timers are off. */
	static long hookStart() {
		return ENABLED ? System.nanoTime() : 0L;
	}

	/** The pack's code called {@code hook} that began at {@code started} ({@link #hookStart}) is done. */
	static void hookEnd(String hook, long started) {
		if (ENABLED && !disabled) {
			HOOKS.add(hook, System.nanoTime() - started);
		}
	}

	private static boolean unusable() {
		if (!checked) {
			checked = true;
			if (!GL.getCapabilities().OpenGL33) {
				disabled = true;
				LOGGER.warn("GPU timers need OpenGL 3.3 (timestamp queries): switched off");
			} else {
				LOGGER.info("GPU timers on: stage times are logged every {} s", WINDOW_NANOS / 1_000_000_000L);
				windowStart = System.nanoTime();
			}
		}
		return disabled;
	}

	/**
	 * Frame N is complete once the GPU has reached the first mark of frame N+1, which is also when N ends. The GPU runs its
	 * commands in order, so that one result being ready means all of N's are.
	 */
	private static void collectFinished() {
		while (PENDING.size() >= 2) {
			Frame done = PENDING.peekFirst();
			Frame after = second();
			if (done.queries.isEmpty() || after.queries.isEmpty() || !ready(after.queries.get(0))) {
				return;
			}
			long[] stamps = new long[done.queries.size()];
			for (int i = 0; i < stamps.length; i++) {
				stamps[i] = GL33.glGetQueryObjecti64(done.queries.get(i), GL15.GL_QUERY_RESULT);
			}
			long end = GL33.glGetQueryObjecti64(after.queries.get(0), GL15.GL_QUERY_RESULT);
			long[] cpuStamps = done.cpuStamps.stream().mapToLong(Long::longValue).toArray();
			TIMES.addFrame(done.labels, stamps, end, cpuStamps, after.cpuStamps.get(0));
			FREE_QUERIES.addAll(done.queries);
			PENDING.removeFirst();
		}
	}

	private static Frame second() {
		var iterator = PENDING.iterator();
		iterator.next();
		return iterator.next();
	}

	private static boolean ready(int query) {
		return GL15.glGetQueryObjecti(query, GL15.GL_QUERY_RESULT_AVAILABLE) != 0;
	}

	/** A frame whose results never come (a stalled GPU, a frame with no marks) must not hold queries for ever. */
	private static void dropStale() {
		while (PENDING.size() > MAX_PENDING_FRAMES) {
			Frame stale = PENDING.removeFirst();
			for (int query : stale.queries) {
				GL15.glDeleteQueries(query);
			}
		}
	}

	private static void logWindow() {
		long now = System.nanoTime();
		if (now - windowStart < WINDOW_NANOS) {
			return;
		}
		windowStart = now;
		if (TIMES.frames() > 0) {
			LOGGER.info("GPU stage times:\n  {}\n  {}", String.join("\n  ", TIMES.describe(TOP_STAGES)), HOOKS.describe(windowFrames));
		}
		TIMES.reset();
		HOOKS.reset();
		windowFrames = 0;
	}

	private static void turnOff(RuntimeException cause) {
		disabled = true;
		LOGGER.warn("GPU timers switched off: {}", cause.toString());
	}
}
