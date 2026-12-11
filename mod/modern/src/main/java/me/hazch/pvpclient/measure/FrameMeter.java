package me.hazch.pvpclient.measure;

import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The meter inside the game: at most one measurement at a time. Render thread only. */
public final class FrameMeter {

	private static final Logger LOGGER = LoggerFactory.getLogger("pvpclient");
	private static final long NANOS_PER_SECOND = 1_000_000_000L;
	/** Shorter than the seconds between the garbage collector's pauses, so they do not all land on one side. */
	private static final long STRETCH_NANOS = 2 * NANOS_PER_SECOND;
	private static final long WARMUP_NANOS = 300_000_000L;
	/** From this value on, the game's frame rate slider means no limit. */
	private static final int UNLIMITED_FRAMERATE = 260;

	private static MeasureSession session;

	private FrameMeter() {
	}

	static boolean start(MeasureTarget target, int seconds) {
		if (session != null) {
			return false;
		}
		session = new MeasureSession(target,
				new AbMeasurement(seconds * NANOS_PER_SECOND, STRETCH_NANOS, WARMUP_NANOS, new Random()));
		return true;
	}

	static boolean stop() {
		if (session == null) {
			return false;
		}
		session.cancel();
		session = null;
		return true;
	}

	/** Called after every frame; does nothing unless a measurement is running. */
	public static void frameEnd() {
		if (session == null) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level == null) {
			stop();
			LOGGER.info("[medir] cancelada: se salió del mundo");
			return;
		}
		boolean isCountable = minecraft.gui.screen() == null && minecraft.isWindowActive();
		if (session.frameEnd(System.nanoTime(), isCountable)) {
			MeasureSession finished = session;
			session = null;
			publish(minecraft, finished);
		}
	}

	private static void publish(Minecraft minecraft, MeasureSession finished) {
		Options options = minecraft.options;
		int limit = options.framerateLimit().get();
		for (String line : MeasureText.lines(finished.target().label(), finished.report(), finished.activity(),
				finished.target().detail(finished.activity(), finished.frames()), limit < UNLIMITED_FRAMERATE ? limit : 0)) {
			say(minecraft, line);
		}
		if (options.enableVsync().get()) {
			say(minecraft, "Ojo: VSync está activado y tapa las diferencias. Desactívalo y repite.");
		}
	}

	private static void say(Minecraft minecraft, String line) {
		LOGGER.info("[medir] {}", line);
		minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal(line));
	}
}
