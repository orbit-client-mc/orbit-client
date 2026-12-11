package me.hazch.pvpclient.visual.bench;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The chat commands that put the world in the same state at the start of every run: still day, clear sky, nothing spawning,
 * a ring of armor stands for the shadow pass to draw, and the player hovering high over the spawn.
 *
 * <p>The game cuts a chat line at 100 characters without saying so, and a command cut in the middle fails, so every line here is
 * short and a test holds them to {@link #MAX_LENGTH}. Numbers are written with {@link Locale#ROOT}: with a Spanish locale
 * {@code %.1f} would write a comma, and the command would not parse.
 */
final class BenchCommands {

	/** The game sends at most this many characters of a chat line. */
	static final int MAX_LENGTH = 100;
	/** How far above the spawn the player hovers, in blocks. */
	static final int HOVER_HEIGHT = 30;
	/** Time of day: the morning, with the sun low enough to throw long shadows. */
	static final int TIME_OF_DAY = 2000;
	/** The stands are spread over a disc, from this far from the spawn (in blocks)... */
	static final double STAND_MIN_RADIUS = 5.0;
	/** ...to this far. */
	static final double STAND_MAX_RADIUS = 24.0;
	private static final double GOLDEN_ANGLE = Math.PI * (3.0 - Math.sqrt(5.0));

	private BenchCommands() {
	}

	/**
	 * The commands of the setup, in order, for a world whose spawn is at the given block. The stands of an earlier run are removed
	 * first (they are kept in the world), and the teleport is last.
	 */
	static List<String> setup(int spawnX, int spawnY, int spawnZ, int stands) {
		List<String> commands = new ArrayList<>();
		commands.add("/gamerule doDaylightCycle false");
		commands.add("/gamerule doWeatherCycle false");
		commands.add("/gamerule doMobSpawning false");
		commands.add("/time set " + TIME_OF_DAY);
		commands.add("/weather clear 1000000");
		commands.add("/kill @e[type=ArmorStand]");
		for (int i = 0; i < stands; i++) {
			commands.add(summon(spawnX, spawnY, spawnZ, i, stands));
		}
		commands.add(String.format(Locale.ROOT, "/tp @p %.1f %d %.1f %.1f %.1f", spawnX + 0.5, spawnY + HOVER_HEIGHT, spawnZ + 0.5,
			CameraPath.yawAt(0), CameraPath.pitchAt(0)));
		return List.copyOf(commands);
	}

	/** The stand number {@code index} of {@code count}: a sunflower spiral, which spreads them evenly over the disc. */
	private static String summon(int spawnX, int spawnY, int spawnZ, int index, int count) {
		double angle = index * GOLDEN_ANGLE;
		double radius = STAND_MIN_RADIUS + (STAND_MAX_RADIUS - STAND_MIN_RADIUS) * Math.sqrt((index + 0.5) / count);
		return String.format(Locale.ROOT, "/summon ArmorStand %.1f %d %.1f {NoGravity:1b,ShowArms:1b}",
			spawnX + 0.5 + radius * Math.cos(angle), spawnY, spawnZ + 0.5 + radius * Math.sin(angle));
	}
}
