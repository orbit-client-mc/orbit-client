package me.hazch.pvpclient.nametags;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.performance.PerformanceModule;
import me.hazch.pvpclient.probe.CostProbes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4fc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Draws name tags, reusing their prepared text. Used from the render thread only. */
public final class NameTagRendering {
	enum Mode {
		/** Vanilla draws every name; only the time is measured. */
		OFF,
		ON,
		/** Like {@code ON}, but every reused text is also prepared again and compared. */
		VERIFY
	}

	private static final Logger LOGGER = LoggerFactory.getLogger("pvpclient");
	private static final long REPORT_EVERY_NANOS = 5_000_000_000L;
	private static final NameTagTextCache<Font.PreparedText> CACHE = new NameTagTextCache<>();
	private static final NameTagStats STATS = new NameTagStats();

	private static Mode mode = Mode.ON;
	/** What the saved option said the last time it was read: only a change in it moves the mode. */
	private static boolean isSettingOn = true;
	/** What the meter holds it at, or {@code null} to use the chosen mode. */
	private static Mode forced;
	/** Every name drawn since the game started; unlike the counters, a change of mode does not reset it. */
	private static long namesSeen;
	private static boolean reporting;
	private static long passStart;
	private static long lastReport;
	private static long reportedDraws;

	private NameTagRendering() {
	}

	public static void beginPass() {
		followSetting();
		passStart = System.nanoTime();
		CACHE.beginPass(passStart, Language.getInstance());
	}

	public static void endPass() {
		long now = System.nanoTime();
		STATS.pass(now - passStart);
		if (reporting && now - lastReport >= REPORT_EVERY_NANOS && STATS.draws() != reportedDraws) {
			lastReport = now;
			reportedDraws = STATS.draws();
			LOGGER.info("[nombres] {}", status());
		}
	}

	/**
	 * Draws one name, doing what {@code Font.drawInBatch(Component, ...)} does.
	 *
	 * @return {@code false} if the cache is off and the caller has to make the vanilla call
	 */
	public static boolean draw(Font font, Component text, float x, float y, int color, boolean shadow,
			Matrix4fc pose, MultiBufferSource buffers, Font.DisplayMode displayMode, int backgroundColor, int light) {
		STATS.draw();
		namesSeen++;
		if (CostProbes.NAMES.shouldSkip()) {
			// Taken as drawn: the meter is learning what the names cost by leaving them out.
			return true;
		}
		Mode current = effectiveMode();
		if (current == Mode.OFF) {
			return false;
		}
		NameTagTextCache.Key key = new NameTagTextCache.Key(font, text, x, y, color, shadow, backgroundColor);
		Font.PreparedText prepared = CACHE.lookup(key, passStart);
		if (prepared == null) {
			FormattedCharSequence sequence = text.getVisualOrderText();
			prepared = font.prepareText(sequence, x, y, color, shadow, false, backgroundColor);
			if (CACHE.store(key, sequence, prepared, passStart)) {
				STATS.stored();
			} else {
				STATS.skipped();
			}
		} else {
			STATS.hit();
			if (current == Mode.VERIFY) {
				prepared = verified(font, key, prepared);
			}
		}
		prepared.visit(Font.GlyphVisitor.forMultiBufferSource(buffers, pose, displayMode, light));
		return true;
	}

	/** The cached text if a fresh one emits the same; otherwise the fresh one, and the entry is dropped. */
	private static Font.PreparedText verified(Font font, NameTagTextCache.Key key, Font.PreparedText cached) {
		Font.PreparedText fresh = font.prepareText(key.text().getVisualOrderText(), key.x(), key.y(), key.color(),
				key.shadow(), false, key.backgroundColor());
		boolean matched = PreparedTextContent.matches(cached, fresh);
		STATS.verified(matched);
		if (matched) {
			return cached;
		}
		CACHE.forget(key);
		return fresh;
	}

	/** Fonts were rebuilt: every cached glyph is stale. */
	public static void invalidate() {
		CACHE.invalidate();
	}

	/** Switches mode and starts counting again, so each mode is measured on its own. */
	static void setMode(Mode newMode) {
		mode = newMode;
		CACHE.invalidate();
		STATS.reset();
		reportedDraws = 0;
		lastReport = System.nanoTime();
	}

	/** Applies the saved option when it changed, from the module screen or from a profile. */
	static void followSetting() {
		boolean isOn = ClientConfig.get(PerformanceModule.NAME_TAG_CACHE);
		if (isOn != isSettingOn) {
			isSettingOn = isOn;
			setMode(isOn ? Mode.ON : Mode.OFF);
		}
	}

	/** The command's choice: saved, so the module screen shows it too. Verifying lasts until the next change. */
	static void select(Mode requested) {
		isSettingOn = requested != Mode.OFF;
		ClientConfig.set(PerformanceModule.NAME_TAG_CACHE, isSettingOn);
		setMode(requested);
	}

	static Mode mode() {
		return mode;
	}

	/** Holds a mode for the meter without saving or counting anything anew; {@code null} releases it. */
	static void force(Mode held) {
		forced = held;
	}

	static Mode effectiveMode() {
		return forced != null ? forced : mode;
	}

	static long namesSeen() {
		return namesSeen;
	}

	/** From the first command on, the status also goes to the log every few seconds. */
	static void startReporting() {
		reporting = true;
	}

	static String counters() {
		return STATS.summary();
	}

	static String status() {
		return "modo=" + mode + " fps=" + Minecraft.getInstance().getFps() + " en_cache=" + CACHE.size() + " "
				+ counters();
	}
}
