package me.hazch.pvpclient.visual.bench;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.Test;

class BenchRunTest {

	private static final long FRAME_NANOS = 8_000_000L;

	private static BenchSettings settings(String... keyValues) {
		Properties properties = new Properties();
		properties.setProperty("pvpclient.bench", "true");
		properties.setProperty("pvpclient.bench.frames", "600");
		properties.setProperty("pvpclient.bench.warmup", "5");
		for (int i = 0; i < keyValues.length; i += 2) {
			properties.setProperty(keyValues[i], keyValues[i + 1]);
		}
		return BenchSettings.from(properties);
	}

	private static final List<String> COMMANDS = List.of("/one", "/two", "/three");

	/** A run being fed ticks as the game would, with {@code framesPerTick} frames drawn between two ticks. */
	private static final class Game {

		final BenchRun run;
		final List<BenchRun.Step> steps = new ArrayList<>();
		boolean titleShown = true;
		boolean inWorld;
		int framesPerTick = 3;
		/** A frame is drawn only on every this many ticks: 3 is a game that draws 6.7 frames a second. */
		int frameEveryTicks = 1;
		long now;
		int ticks;

		Game(BenchSettings settings) {
			run = new BenchRun(settings, () -> COMMANDS);
		}

		BenchRun.Step tick() {
			ticks++;
			BenchRun.Step step = run.tick(titleShown && !inWorld, inWorld);
			if (step.action() != BenchRun.Action.NONE) {
				steps.add(step);
			}
			if (step.action() == BenchRun.Action.START_WORLD) {
				inWorld = true;
			}
			for (int i = 0; i < framesPerTick && ticks % frameEveryTicks == 0; i++) {
				now += FRAME_NANOS;
				run.frame(now);
			}
			return step;
		}

		void until(BenchRun.Phase phase, int limit) {
			for (int i = 0; i < limit && run.phase() != phase; i++) {
				tick();
			}
		}

		List<BenchRun.Action> actions() {
			return steps.stream().map(BenchRun.Step::action).toList();
		}
	}

	@Test
	void aWholeRunDoesTheStepsInOrder() {
		Game game = new Game(settings());

		game.until(BenchRun.Phase.DONE, 100_000);

		assertThat(game.run.phase()).isEqualTo(BenchRun.Phase.DONE);
		assertThat(game.actions()).containsExactly(BenchRun.Action.START_WORLD, BenchRun.Action.TAKE_OFF, BenchRun.Action.SEND,
			BenchRun.Action.SEND, BenchRun.Action.SEND, BenchRun.Action.BEGIN_MEASURE, BenchRun.Action.END_MEASURE,
			BenchRun.Action.SHUTDOWN);
		assertThat(game.steps.stream().filter(s -> s.action() == BenchRun.Action.SEND).map(BenchRun.Step::command))
			.containsExactlyElementsOf(COMMANDS);
	}

	@Test
	void theWorldIsOpenedOnceTheTitleScreenHasShownForAMoment() {
		Game game = new Game(settings());

		for (int i = 0; i < BenchRun.TITLE_SETTLE_TICKS - 1; i++) {
			assertThat(game.tick().action()).isEqualTo(BenchRun.Action.NONE);
		}
		assertThat(game.tick().action()).isEqualTo(BenchRun.Action.START_WORLD);
	}

	@Test
	void theSetupWaitsForTheWorldToSettleAndPacesTheCommands() {
		Game game = new Game(settings());
		game.until(BenchRun.Phase.SETUP, 1000);
		int takeOffAt = game.ticks;
		game.until(BenchRun.Phase.WARMUP, 1000);

		assertThat(takeOffAt).isGreaterThan(BenchRun.TITLE_SETTLE_TICKS + BenchRun.WORLD_SETTLE_TICKS - 5);
		// The commands are sent at least COMMAND_GAP_TICKS apart.
		int sent = (int) game.steps.stream().filter(s -> s.action() == BenchRun.Action.SEND).count();
		assertThat(sent).isEqualTo(COMMANDS.size());
		assertThat(game.ticks - takeOffAt).isGreaterThanOrEqualTo(COMMANDS.size() * BenchRun.COMMAND_GAP_TICKS + BenchRun.SETUP_SETTLE_TICKS);
	}

	@Test
	void theCameraIsTheRunsOnlyWhileItWarmsUpAndMeasures() {
		Game game = new Game(settings());

		game.until(BenchRun.Phase.SETUP, 1000);
		assertThat(game.run.drivesCamera()).isFalse();
		game.until(BenchRun.Phase.WARMUP, 1000);
		assertThat(game.run.drivesCamera()).isTrue();
		game.until(BenchRun.Phase.FINISH, 100_000);
		assertThat(game.run.drivesCamera()).isFalse();
	}

	@Test
	void theCameraTurnsTheSameWayInEveryRun() {
		Game first = new Game(settings());
		Game second = new Game(settings());
		second.framesPerTick = 7;
		List<Float> yawsFirst = new ArrayList<>();
		List<Float> yawsSecond = new ArrayList<>();

		first.until(BenchRun.Phase.WARMUP, 1000);
		second.until(BenchRun.Phase.WARMUP, 1000);
		for (int i = 0; i < 50; i++) {
			first.tick();
			second.tick();
			yawsFirst.add(first.run.yaw());
			yawsSecond.add(second.run.yaw());
		}

		assertThat(yawsFirst).isEqualTo(yawsSecond);
		assertThat(yawsFirst.get(49)).isGreaterThan(yawsFirst.get(0));
	}

	@Test
	void framesAreOnlyCountedWhileMeasuring() {
		Game game = new Game(settings());
		game.framesPerTick = 1;
		game.until(BenchRun.Phase.MEASURE, 100_000);

		// The tick that began the measure drew one frame, which only starts the clock; the warm-up before it drew many, none counted.
		assertThat(game.run.stats()).isNull();
		game.tick();
		assertThat(game.run.stats().frames()).isEqualTo(1);
	}

	@Test
	void theMeasureEndsOnAWholeLapOnceThereAreEnoughFrames() {
		// 600 frames at 3 per tick are there after 200 ticks, far before the lap ends at tick 600.
		Game game = new Game(settings());

		game.until(BenchRun.Phase.FINISH, 100_000);

		assertThat(game.run.measureTicks()).isEqualTo(CameraPath.LAP_TICKS);
		assertThat(game.run.truncated()).isFalse();
		assertThat(game.run.stats().frames()).isGreaterThanOrEqualTo(600);
	}

	@Test
	void aFasterGameGetsTheSameWholeLap() {
		Game game = new Game(settings());
		game.framesPerTick = 12;

		game.until(BenchRun.Phase.FINISH, 100_000);

		assertThat(game.run.measureTicks()).isEqualTo(CameraPath.LAP_TICKS);
	}

	@Test
	void aGameThatNeedsMoreThanALapGoesOnToTheEndOfThatLap() {
		Game game = new Game(settings("pvpclient.bench.frames", "3000"));
		game.framesPerTick = 3;

		game.until(BenchRun.Phase.FINISH, 100_000);

		// 3000 frames at 3 per tick take 1000 ticks: the next end of a lap is tick 1200.
		assertThat(game.run.measureTicks()).isEqualTo(2 * CameraPath.LAP_TICKS);
		assertThat(game.run.truncated()).isFalse();
	}

	@Test
	void aGameTooSlowToGetTheFramesIsCutShortAndSaysSo() {
		Game game = new Game(settings("pvpclient.bench.frames", "6000"));
		game.framesPerTick = 1;
		game.frameEveryTicks = 3;

		game.until(BenchRun.Phase.FINISH, 100_000);

		assertThat(game.run.phase()).isEqualTo(BenchRun.Phase.FINISH);
		assertThat(game.run.truncated()).isTrue();
		assertThat(game.run.stats().frames()).isLessThan(6000);
	}

	@Test
	void aMeasureWithoutAnyFrameFails() {
		Game game = new Game(settings());
		game.framesPerTick = 0;

		game.until(BenchRun.Phase.FAILED, 100_000);

		assertThat(game.run.phase()).isEqualTo(BenchRun.Phase.FAILED);
		assertThat(game.run.failure()).contains("no frame");
	}

	@Test
	void theGameIsClosedWhenDoneOnlyIfAsked() {
		Game closing = new Game(settings());
		closing.until(BenchRun.Phase.DONE, 100_000);
		Game staying = new Game(settings("pvpclient.bench.exit", "false"));
		staying.until(BenchRun.Phase.DONE, 100_000);

		assertThat(closing.actions()).contains(BenchRun.Action.SHUTDOWN);
		assertThat(staying.actions()).doesNotContain(BenchRun.Action.SHUTDOWN);
	}

	@Test
	void withoutATitleScreenTheRunGivesUp() {
		Game game = new Game(settings());
		game.titleShown = false;

		game.until(BenchRun.Phase.FAILED, 10_000);

		assertThat(game.run.phase()).isEqualTo(BenchRun.Phase.FAILED);
		assertThat(game.run.failure()).contains("title");
		assertThat(game.actions()).isEmpty();
	}

	@Test
	void aWorldThatNeverOpensMakesTheRunGiveUp() {
		BenchRun run = new BenchRun(settings(), () -> COMMANDS);
		BenchRun.Step step = BenchRun.Step.NONE;
		for (int i = 0; i < BenchRun.TITLE_SETTLE_TICKS; i++) {
			step = run.tick(true, false);
		}
		assertThat(step.action()).isEqualTo(BenchRun.Action.START_WORLD);

		for (int i = 0; i < BenchRun.WORLD_TIMEOUT_TICKS + 2 && run.phase() != BenchRun.Phase.FAILED; i++) {
			run.tick(true, false);
		}

		assertThat(run.phase()).isEqualTo(BenchRun.Phase.FAILED);
		assertThat(run.failure()).contains("world");
	}

	@Test
	void aWorldThatClosesDuringTheRunMakesItGiveUp() {
		Game game = new Game(settings());
		game.until(BenchRun.Phase.WARMUP, 1000);

		game.inWorld = false;
		game.titleShown = true;
		game.tick();

		assertThat(game.run.phase()).isEqualTo(BenchRun.Phase.FAILED);
		assertThat(game.run.failure()).contains("closed");
	}

	@Test
	void aFailedRunDoesNothingMore() {
		BenchRun run = new BenchRun(settings(), () -> COMMANDS);
		run.fail("because");

		assertThat(run.tick(true, false)).isEqualTo(BenchRun.Step.NONE);
		assertThat(run.phase()).isEqualTo(BenchRun.Phase.FAILED);
		assertThat(run.failure()).isEqualTo("because");
		assertThat(run.drivesCamera()).isFalse();
	}
}
