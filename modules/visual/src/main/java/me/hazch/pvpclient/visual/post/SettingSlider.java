package me.hazch.pvpclient.visual.post;

import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.render.platform.GlStateManager;

/**
 * A slider over the values of a shader option, the way the game's own sliders work (press, drag, release) but on a list of values
 * instead of a game option. It tells {@link Chooser} each time the nearest value changes, and shows the text it gives back.
 */
final class SettingSlider extends ButtonWidget {

	/** What the screen does when the slider lands on another value. */
	@FunctionalInterface
	interface Chooser {
		/** Takes the position (0 is the first value) and returns the text the button shows from now on. */
		String choose(int index);
	}

	private static final int KNOB_WIDTH = 8;
	private static final int KNOB_HALF = KNOB_WIDTH / 2;
	private static final int KNOB_TEXTURE_V = 66;
	private static final int KNOB_RIGHT_TEXTURE_U = 196;
	private static final int KNOB_TEXTURE_HEIGHT = 20;

	private final int count;
	private final Chooser chooser;
	private int index;
	private boolean dragging;

	/** {@code index} is where the slider starts among {@code count} values (at least two); -1 if the current value is not one of them. */
	SettingSlider(int id, int x, int y, int width, int height, String message, int count, int index, Chooser chooser) {
		super(id, x, y, width, height, message);
		if (count < 2) {
			throw new IllegalArgumentException("A slider needs at least two values, not " + count);
		}
		this.count = count;
		this.index = Math.max(-1, Math.min(count - 1, index));
		this.chooser = Objects.requireNonNull(chooser, "chooser");
	}

	@Override
	protected int getYImage(boolean hovered) {
		return 0;
	}

	@Override
	protected void renderBackground(Minecraft minecraft, int mouseX, int mouseY) {
		if (!visible) {
			return;
		}
		if (dragging) {
			moveTo(mouseX);
		}
		minecraft.getTextureManager().bind(WIDGETS_LOCATION);
		GlStateManager.color4f(1.0F, 1.0F, 1.0F, 1.0F);
		int knob = x + (int) ((double) Math.max(0, index) / (count - 1) * (width - KNOB_WIDTH));
		drawTexture(knob, y, 0, KNOB_TEXTURE_V, KNOB_HALF, KNOB_TEXTURE_HEIGHT);
		drawTexture(knob + KNOB_HALF, y, KNOB_RIGHT_TEXTURE_U, KNOB_TEXTURE_V, KNOB_HALF, KNOB_TEXTURE_HEIGHT);
	}

	@Override
	public boolean mouseClicked(Minecraft minecraft, int mouseX, int mouseY) {
		if (!super.mouseClicked(minecraft, mouseX, mouseY)) {
			return false;
		}
		dragging = true;
		moveTo(mouseX);
		return true;
	}

	@Override
	public void mouseReleased(int mouseX, int mouseY) {
		dragging = false;
	}

	private void moveTo(int mouseX) {
		double fraction = (double) (mouseX - (x + KNOB_HALF)) / (width - KNOB_WIDTH);
		int nearest = (int) Math.round(Math.max(0.0, Math.min(1.0, fraction)) * (count - 1));
		if (nearest != index) {
			index = nearest;
			message = chooser.choose(nearest);
		}
	}
}
