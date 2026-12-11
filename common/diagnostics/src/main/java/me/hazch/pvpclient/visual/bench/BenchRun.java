package me.hazch.pvpclient.visual.bench;

import java.util.List;
import java.util.function.Supplier;

/**
 * The steps of one benchmark run, with no game in it: it is told what it sees each tick (a title screen, a world) and answers with
 * what to do next. The glue does what it says and nothing else, so the order of a run is something a test can check.
 *
 * <pre>
 * WAIT_TITLE  the title screen shows                 -> START_WORLD (open the world of the seed)
 * WAIT_WORLD  the world is there, a moment to settle -> TAKE_OFF (flying), the setup begins
 * SETUP       the commands, one every other tick, the last of them the teleport
 * WARMUP      the camera turns, nothing is counted   -> BEGIN_MEASURE
 * MEASURE     the camera turns, frames are counted   -> END_MEASURE (at the end of a lap, once there are enough frames)
 * FINISH      a moment for the last commands         -> SHUTDOWN
 * </pre>
 *
 * <p>The measure ends at the end of a lap of the camera, so that two runs have seen the same whole laps whatever their frame rate.
 * A run that cannot go on (no title screen, no world, the world closed, a rate too low to ever get the frames) stops with a reason;
 * a slow one ends with the frames it has, marked {@link #truncated()}.
 */
public final class BenchRun {

	public enum Phase { WAIT_TITLE, WAIT_WORLD, SETUP, WARMUP, MEASURE, FINISH, DONE, FAILED }

	public enum Action { NONE, START_WORLD, TAKE_OFF, SEND, BEGIN_MEASURE, END_MEASURE, SHUTDOWN }

	/** What to do after a tick; {@code command} is the chat line of a SEND and empty otherwise. */
	public record Step(Action action, String command) {
		static final Step NONE = new Step(Action.NONE, "");

		static Step of(Action action) {
			return new Step(action, "");
		}
	}

	static final int TITLE_SETTLE_TICKS = 20;
	static final int TITLE_TIMEOUT_TICKS = 20 * 30;
	static final int WORLD_TIMEOUT_TICKS = 20 * 180;
	/** Ticks in the world before the setup, for the first chunks to arrive. */
	static final int WORLD_SETTLE_TICKS = 60;
	static final int COMMAND_GAP_TICKS = 2;
	/** Ticks after the last command, for the server to have done them. */
	static final int SETUP_SETTLE_TICKS = 40;
	static final int FINISH_WAIT_TICKS = 20;
	/** Slower than this, a run is cut short rather than left to take for ever. */
	static final int MIN_FPS = 10;
	private static final int TICKS_PER_SECOND = 20;

	private final BenchSettings settings;
	private final Supplier<List<String>> setupCommands;
	private final FrameTimes times = new FrameTimes();
	private final int maxMeasureTicks;

	private Phase phase = Phase.WAIT_TITLE;
	private String failure = "";
	private int ticksInPhase;
	private int ticksInWorld;
	private int pathTick;
	private int measureTicks;
	private boolean truncated;
	private List<String> commands = List.of();
	private int nextCommand;

	/** @param setupCommands asked once, when the world is there, for the commands of the setup (they depend on the spawn) */
	public BenchRun(BenchSettings settings, Supplier<List<String>> setupCommands) {
		this.settings = settings;
		this.setupCommands = setupCommands;
		this.maxMeasureTicks = (settings.frames() / MIN_FPS + 1) * TICKS_PER_SECOND + CameraPath.LAP_TICKS;
	}

	/** One client tick. {@code titleShown}: a screen is open and there is no world; {@code inWorld}: world and player exist. */
	public Step tick(boolean titleShown, boolean inWorld) {
		ticksInPhase++;
		if (inWorld) {
			ticksInWorld++;
		}
		if (!inWorld && (phase == Phase.SETUP || phase == Phase.WARMUP || phase == Phase.MEASURE)) {
			return fail("the world closed during the run");
		}
		return switch (phase) {
			case WAIT_TITLE -> waitTitle(titleShown, inWorld);
			case WAIT_WORLD -> waitWorld(inWorld);
			case SETUP -> setup();
			case WARMUP -> warmup();
			case MEASURE -> measure();
			case FINISH -> finish();
			case DONE, FAILED -> Step.NONE;
		};
	}

	/** One frame of the world has been drawn; counted only while measuring. */
	public void frame(long nowNanos) {
		if (phase == Phase.MEASURE) {
			times.frame(nowNanos);
		}
	}

	/** Gives the run up: it does nothing more, and says why. */
	public Step fail(String reason) {
		phase = Phase.FAILED;
		failure = reason;
		return Step.NONE;
	}

	public Phase phase() {
		return phase;
	}

	public String failure() {
		return failure;
	}

	/** Whether the camera is the run's to turn (the warm-up and the measure). */
	public boolean drivesCamera() {
		return phase == Phase.WARMUP || phase == Phase.MEASURE;
	}

	public float yaw() {
		return CameraPath.yawAt(pathTick);
	}

	public float pitch() {
		return CameraPath.pitchAt(pathTick);
	}

	/** The measure ended without the frames asked for, because the game was too slow to get them in a fair time. */
	public boolean truncated() {
		return truncated;
	}

	public int measureTicks() {
		return measureTicks;
	}

	public FrameStats stats() {
		return times.stats();
	}

	private Step waitTitle(boolean titleShown, boolean inWorld) {
		if (inWorld) {
			enter(Phase.WAIT_WORLD);
			return Step.NONE;
		}
		if (titleShown && ticksInPhase >= TITLE_SETTLE_TICKS) {
			enter(Phase.WAIT_WORLD);
			return Step.of(Action.START_WORLD);
		}
		return ticksInPhase > TITLE_TIMEOUT_TICKS ? fail("the title screen never showed") : Step.NONE;
	}

	private Step waitWorld(boolean inWorld) {
		if (!inWorld) {
			return ticksInPhase > WORLD_TIMEOUT_TICKS ? fail("the world did not open in time") : Step.NONE;
		}
		if (ticksInWorld < WORLD_SETTLE_TICKS) {
			return Step.NONE;
		}
		commands = setupCommands.get();
		nextCommand = 0;
		enter(Phase.SETUP);
		return Step.of(Action.TAKE_OFF);
	}

	private Step setup() {
		if (nextCommand < commands.size()) {
			if (ticksInPhase % COMMAND_GAP_TICKS == 0) {
				return new Step(Action.SEND, commands.get(nextCommand++));
			}
			return Step.NONE;
		}
		if (ticksInPhase >= commands.size() * COMMAND_GAP_TICKS + SETUP_SETTLE_TICKS) {
			pathTick = 0;
			enter(Phase.WARMUP);
		}
		return Step.NONE;
	}

	private Step warmup() {
		pathTick++;
		if (ticksInPhase >= settings.warmupTicks()) {
			measureTicks = 0;
			enter(Phase.MEASURE);
			return Step.of(Action.BEGIN_MEASURE);
		}
		return Step.NONE;
	}

	private Step measure() {
		pathTick++;
		measureTicks++;
		boolean enough = times.count() >= settings.frames() && measureTicks % CameraPath.LAP_TICKS == 0;
		boolean tooLong = measureTicks >= maxMeasureTicks;
		if (!enough && !tooLong) {
			return Step.NONE;
		}
		truncated = times.count() < settings.frames();
		if (times.count() == 0) {
			return fail("no frame was drawn while measuring");
		}
		enter(Phase.FINISH);
		return Step.of(Action.END_MEASURE);
	}

	private Step finish() {
		if (ticksInPhase < FINISH_WAIT_TICKS) {
			return Step.NONE;
		}
		enter(Phase.DONE);
		return settings.exitWhenDone() ? Step.of(Action.SHUTDOWN) : Step.NONE;
	}

	private void enter(Phase next) {
		phase = next;
		ticksInPhase = 0;
	}
}
