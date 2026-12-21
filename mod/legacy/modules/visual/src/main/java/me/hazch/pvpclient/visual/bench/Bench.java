package me.hazch.pvpclient.visual.bench;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.visual.LegacyVisualOptions;
import me.hazch.pvpclient.visual.post.PackBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.gen.WorldGeneratorType;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;

/**
 * A benchmark run for the game, to tell with numbers whether a setting is faster: it opens a world of a fixed seed, hovers over
 * its spawn turning the same way every time, draws a number of frames, writes down how long they took and closes the game. Two runs
 * that differ in one setting are then two measures of the same scene.
 *
 * <p>It is off unless the game is started with {@code -Dpvpclient.bench=true} ({@link BenchSettings} lists the rest), and then it
 * is all of this class: two hooks (a client tick and one call per frame) and the file it writes in {@code pvpclient-bench/}. What
 * it does is decided by {@link BenchRun}; this class only does it. A run that cannot go on says why in the log and leaves the game
 * open, as it is.
 *
 * <p>To compare a setting, force it for the run with {@code -Dpvpclient.opt.<section>.<key>=<value>} (for instance
 * {@code -Dpvpclient.opt.visual.shadowReuse=false}): that never reaches {@code pvpclient.json}.
 */
public final class Bench {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Bench");
	private static final BenchSettings SETTINGS = BenchSettings.from(System.getProperties());
	/** A constant, so a game that is not being measured pays nothing for the call each frame makes. */
	private static final boolean ENABLED = SETTINGS.enabled();
	private static final String WORLD_NAME = "PvPClient bench";
	private static final String RESULT_FOLDER = "pvpclient-bench";
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT);

	private static BenchRun run;
	private static Minecraft game;
	private static BenchRun.Phase lastPhase;
	private static boolean over;
	/** Whether this run is the one that makes the world, so it was still making chunks and is not to be compared. */
	private static boolean priming;
	private static boolean pauseOnUnfocusChanged;
	private static boolean pauseOnUnfocusBefore;
	/** Whether the world is not saving, because the measure is on. */
	private static boolean savingOff;

	private Bench() {
	}

	/** Called once at start-up; does nothing unless the run was asked for. */
	public static void install() {
		if (!ENABLED) {
			return;
		}
		SETTINGS.warnings().forEach(warning -> LOGGER.warn("BENCH {}", warning));
		LOGGER.info("BENCH ON: at least {} frames after {} s of warm-up, seed {}, {} armor stands, close when done: {}", SETTINGS.frames(),
			SETTINGS.warmupSeconds(), SETTINGS.seed(), SETTINGS.stands(), SETTINGS.exitWhenDone());
		run = new BenchRun(SETTINGS, Bench::setupCommands);
		MinecraftClientEvents.TICK_END.register(Bench::tick);
	}

	/** Called once for each frame of the world that is drawn. */
	public static void frame() {
		if (ENABLED && run != null) {
			run.frame(System.nanoTime());
		}
	}

	private static void tick(Minecraft minecraft) {
		if (over) {
			return;
		}
		try {
			game = minecraft;
			boolean inWorld = minecraft.world != null && minecraft.player != null;
			perform(minecraft, run.tick(minecraft.screen != null && minecraft.world == null, inWorld));
			if (run.drivesCamera() && minecraft.player != null) {
				minecraft.player.yaw = run.yaw();
				minecraft.player.pitch = run.pitch();
			}
		} catch (RuntimeException e) {
			LOGGER.error("BENCH the run failed", e);
			run.fail(e.toString());
		}
		logPhaseChange(minecraft);
	}

	private static void logPhaseChange(Minecraft minecraft) {
		if (run.phase() == lastPhase) {
			return;
		}
		lastPhase = run.phase();
		LOGGER.info("BENCH {}", lastPhase);
		if (lastPhase == BenchRun.Phase.FAILED) {
			LOGGER.error("BENCH FAILED: {}. The game is left open as it is.", run.failure());
			restoreOptions(minecraft);
			over = true;
		} else if (lastPhase == BenchRun.Phase.DONE) {
			restoreOptions(minecraft);
			over = true;
		}
	}

	private static void perform(Minecraft minecraft, BenchRun.Step step) {
		switch (step.action()) {
			case START_WORLD -> startWorld(minecraft);
			case TAKE_OFF -> {
				minecraft.player.abilities.flying = true;
				minecraft.player.syncAbilities();
			}
			case SEND -> minecraft.player.sendChat(step.command());
			case BEGIN_MEASURE -> {
				LOGGER.info("BENCH MEASURE START");
				setSaving(minecraft, false);
			}
			case END_MEASURE -> endMeasure(minecraft);
			case SHUTDOWN -> {
				LOGGER.info("BENCH closing the game");
				restoreOptions(minecraft);
				minecraft.stop();
			}
			case NONE -> {
			}
		}
	}

	private static void startWorld(Minecraft minecraft) {
		priming = !Files.isDirectory(minecraft.gameDir.toPath().resolve("saves").resolve(SETTINGS.worldFolder()));
		logConditions(minecraft);
		pauseOnUnfocusBefore = minecraft.options.pauseOnUnfocus;
		minecraft.options.pauseOnUnfocus = false;
		pauseOnUnfocusChanged = true;
		LOGGER.info("BENCH opening the world {} ({})", SETTINGS.worldFolder(), priming ? "new: it will be generated" : "already made");
		WorldSettings world = new WorldSettings(SETTINGS.seed(), WorldSettings.GameMode.CREATIVE, true, false, WorldGeneratorType.DEFAULT)
			.enableCommands();
		minecraft.startGame(SETTINGS.worldFolder(), WORLD_NAME, world);
	}

	private static void logConditions(Minecraft minecraft) {
		LOGGER.info("BENCH pack={} renderDistance={} vsync={} window={}x{} options forced for this run: {}",
			PackBridge.chosenPack(minecraft), minecraft.options.viewDistance, minecraft.options.vsync, minecraft.width, minecraft.height,
			ClientConfig.sessionOverrides());
		if (minecraft.options.vsync) {
			LOGGER.warn("BENCH vsync is on: the frame times will gather around the refresh of the monitor. Turn it off for a fair comparison.");
		}
		if (Boolean.getBoolean("pvpclient.gputimers")) {
			LOGGER.warn("BENCH the GPU timers are on and cost a little: use the same setting in the runs to compare.");
		}
		LOGGER.info("BENCH keep the window in front and do not touch the mouse or the keyboard until it closes.");
	}

	private static List<String> setupCommands() {
		BlockPos spawn = game.world.getSpawnPoint();
		return BenchCommands.setup(spawn.getX(), spawn.getY(), spawn.getZ(), SETTINGS.stands());
	}

	private static void endMeasure(Minecraft minecraft) {
		LOGGER.info("BENCH MEASURE END after {} ticks", run.measureTicks());
		FrameStats stats = run.stats();
		if (stats != null) {
			BenchReport.Meta meta = meta(minecraft, run.truncated());
			BenchReport.summary(meta, stats).forEach(line -> LOGGER.info(line));
			writeFile(minecraft, meta, stats);
		}
		restoreSaving(minecraft);
	}

	/**
	 * Stops the world from saving while the measure runs (the autosave comes every 45 seconds and is a hitch in it), or lets it save
	 * again. The chat commands for this ({@code /save-off}, {@code /save-on}) exist only on a dedicated server, so the flag they set is
	 * set here. It is read by the server thread only when it saves, so a write from the client thread is enough.
	 */
	private static void setSaving(Minecraft minecraft, boolean enabled) {
		if (minecraft.getServer() == null) {
			LOGGER.warn("BENCH there is no server of this world to stop from saving");
			return;
		}
		for (ServerWorld world : minecraft.getServer().worlds) {
			if (world != null) {
				world.savingDisabled = !enabled;
			}
		}
		savingOff = !enabled;
		LOGGER.info("BENCH saving of the world is {}", enabled ? "on" : "off");
	}

	/** A world with saving off is not saved when the game closes, so this is done before anything that closes it. */
	private static void restoreSaving(Minecraft minecraft) {
		if (savingOff) {
			setSaving(minecraft, true);
		}
	}

	private static BenchReport.Meta meta(Minecraft minecraft, boolean truncated) {
		String pack = PackBridge.chosenPack(minecraft);
		String label = SETTINGS.label().isEmpty() ? (pack == null ? "nopack" : BenchSettings.cleanLabel(pack)) : SETTINGS.label();
		return new BenchReport.Meta(label, Instant.now().toString(), pack, PackBridge.packRunning(), ClientConfig.sessionOverrides(),
			ClientConfig.get(LegacyVisualOptions.SHADOW_REUSE), ClientConfig.get(LegacyVisualOptions.SHADOW_REUSE_FRAMES),
			ClientConfig.get(LegacyVisualOptions.EFFECTS_WITH_PACK), minecraft.options.vsync, minecraft.options.viewDistance, minecraft.width,
			minecraft.height, Boolean.getBoolean("pvpclient.gputimers"), priming, truncated, SETTINGS.seed(), SETTINGS.stands(),
			SETTINGS.warmupSeconds(), SETTINGS.frames(), gpuName());
	}

	private static String gpuName() {
		try {
			return GL11.glGetString(GL11.GL_RENDERER);
		} catch (RuntimeException e) {
			LOGGER.warn("BENCH could not read the name of the GPU", e);
			return null;
		}
	}

	private static void writeFile(Minecraft minecraft, BenchReport.Meta meta, FrameStats stats) {
		Path folder = minecraft.gameDir.toPath().resolve(RESULT_FOLDER);
		Path file = folder.resolve("bench-" + STAMP.format(LocalDateTime.now()) + "-" + meta.label() + ".json");
		try {
			Files.createDirectories(folder);
			Files.writeString(file, BenchReport.json(meta, stats), StandardCharsets.UTF_8);
			LOGGER.info("BENCH RESULT file {}", file);
		} catch (IOException e) {
			LOGGER.error("BENCH could not write {}", file, e);
		}
	}

	private static void restoreOptions(Minecraft minecraft) {
		restoreSaving(minecraft);
		if (pauseOnUnfocusChanged) {
			minecraft.options.pauseOnUnfocus = pauseOnUnfocusBefore;
			pauseOnUnfocusChanged = false;
		}
	}
}
