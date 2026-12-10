package me.hazch.pvpclient.gui.screen;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import me.hazch.pvpclient.core.hud.HudGeometry;
import me.hazch.pvpclient.gui.screen.HudSnap.Kind;
import me.hazch.pvpclient.gui.screen.HudSnap.Line;

/**
 * The guide lines a dragged element can snap to, in GUI pixels: screen edges, a small margin inside them, the
 * screen centre, the vanilla hotbar and the row of hearts above it, and the edges and centres of the other elements.
 * Other elements come first so that, at equal distance, aligning with them wins over the screen.
 */
public final class HudGuides {

	/** Space kept from the screen edges, as the default elements use. */
	static final int MARGIN = 4;
	/** Half the width of the vanilla hotbar. */
	static final int HOTBAR_HALF_WIDTH = 91;
	/** Top of the hotbar, from the bottom of the screen. */
	static final int HOTBAR_HEIGHT = 22;
	/** Top of the hearts and food row, from the bottom of the screen. */
	static final int STATUS_HEIGHT = 39;

	private HudGuides() {
	}

	/** Vertical lines (positions on the x axis). */
	public static List<Line> vertical(int screenWidth, int screenHeight, Collection<HudGeometry.Box> others) {
		List<Line> lines = new ArrayList<>();
		for (HudGeometry.Box box : others) {
			addThree(lines, box.x(), box.width(), box.y(), box.y() + box.height());
		}
		float hotbarLeft = screenWidth / 2.0F - HOTBAR_HALF_WIDTH;
		float hotbarRight = screenWidth / 2.0F + HOTBAR_HALF_WIDTH;
		lines.add(new Line(screenWidth / 2.0F, 0, screenHeight, Kind.CENTER));
		lines.add(new Line(hotbarLeft, screenHeight - STATUS_HEIGHT, screenHeight, Kind.HOTBAR));
		lines.add(new Line(hotbarRight, screenHeight - STATUS_HEIGHT, screenHeight, Kind.HOTBAR));
		addScreen(lines, screenWidth, screenHeight);
		return lines;
	}

	/** Horizontal lines (positions on the y axis). */
	public static List<Line> horizontal(int screenWidth, int screenHeight, Collection<HudGeometry.Box> others) {
		List<Line> lines = new ArrayList<>();
		for (HudGeometry.Box box : others) {
			addThree(lines, box.y(), box.height(), box.x(), box.x() + box.width());
		}
		float hotbarLeft = screenWidth / 2.0F - HOTBAR_HALF_WIDTH;
		float hotbarRight = screenWidth / 2.0F + HOTBAR_HALF_WIDTH;
		lines.add(new Line(screenHeight / 2.0F, 0, screenWidth, Kind.CENTER));
		lines.add(new Line(screenHeight - HOTBAR_HEIGHT, hotbarLeft, hotbarRight, Kind.HOTBAR));
		lines.add(new Line(screenHeight - STATUS_HEIGHT, hotbarLeft, hotbarRight, Kind.HOTBAR));
		addScreen(lines, screenHeight, screenWidth);
		return lines;
	}

	private static void addThree(List<Line> lines, float start, float size, float from, float to) {
		lines.add(new Line(start, from, to, Kind.ELEMENT));
		lines.add(new Line(start + size / 2, from, to, Kind.ELEMENT));
		lines.add(new Line(start + size, from, to, Kind.ELEMENT));
	}

	private static void addScreen(List<Line> lines, int size, int across) {
		lines.add(new Line(MARGIN, 0, across, Kind.SCREEN));
		lines.add(new Line(size - MARGIN, 0, across, Kind.SCREEN));
		lines.add(new Line(0, 0, across, Kind.SCREEN));
		lines.add(new Line(size, 0, across, Kind.SCREEN));
	}
}
