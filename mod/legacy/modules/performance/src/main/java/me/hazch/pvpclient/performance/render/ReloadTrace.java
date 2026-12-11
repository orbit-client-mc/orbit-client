package me.hazch.pvpclient.performance.render;

import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Logs who asked the world renderer to reload. A reload throws away every built chunk, so one in the middle
 * of play shows up as chunks reloading; this names the caller. Reloads are rare, so walking the stack is cheap.
 */
public final class ReloadTrace {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Render");
	private static final StackWalker WALKER = StackWalker.getInstance();
	private static final Set<String> SKIPPED = Set.of(
		ReloadTrace.class.getName(),
		"net.minecraft.client.render.world.WorldRenderer");
	private static final int MAX_FRAMES = 3;

	private ReloadTrace() {
	}

	public static void logCaller() {
		String callers = WALKER.walk(frames -> frames
			.filter(frame -> !SKIPPED.contains(frame.getClassName()))
			.limit(MAX_FRAMES)
			.map(frame -> frame.getClassName() + "." + frame.getMethodName() + ":" + frame.getLineNumber())
			.reduce((a, b) -> a + " <- " + b))
			.orElse("unknown");
		LOGGER.info("World renderer reload requested by {}", callers);
	}
}
