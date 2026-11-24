package me.hazch.pvpclient.hud.element;

import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudAnchor;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.hud.HudPlacement;
import me.hazch.pvpclient.core.module.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiElement;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.client.render.TextRenderer;

/**
 * W A S D, the mouse buttons with clicks per second and the space bar, lit while pressed. Labels follow the
 * player's key bindings.
 */
public final class KeystrokesElement implements HudElement {

	static final Option.Bool SHOW_MOUSE = Option.bool("hud", "keystrokesMouse", true);
	static final Option.Bool SHOW_CPS = Option.bool("hud", "keystrokesCps", true);
	static final Option.Bool SHOW_SPACE = Option.bool("hud", "keystrokesSpace", true);
	static final Option.Rgb TEXT_COLOR = Option.rgb("hud", "keystrokesColor", 0xFFFFFF);
	static final Option.Rgb PRESSED_COLOR = Option.rgb("hud", "keystrokesPressedColor", 0xFFFFFF);
	static final Option.IntRange OPACITY = Option.intRange("hud", "keystrokesOpacity", 0, 100, 45);
	static final Option.Bool SHADOW = Option.bool("hud", "keystrokesShadow", false);

	private static final int KEY = 22;
	private static final int GAP = 2;
	private static final int WIDTH = 3 * KEY + 2 * GAP;
	private static final int MOUSE_WIDTH = (WIDTH - GAP) / 2;
	private static final int SPACE_HEIGHT = 12;
	private static final int TEXT_HEIGHT = 8;
	private static final int PRESSED_ALPHA = 0xC0;
	private static final int PRESSED_TEXT = 0xFF000000;
	private static final int OPAQUE = 0xFF000000;
	private static final int PERCENT = 100;
	private static final int ALPHA_MAX = 255;

	private final ClickCounter left = new ClickCounter();
	private final ClickCounter right = new ClickCounter();
	private boolean leftWasDown;
	private boolean rightWasDown;
	private int leftCps;
	private int rightCps;

	public static List<Option<?>> options() {
		return List.of(SHOW_MOUSE, SHOW_CPS, SHOW_SPACE, TEXT_COLOR, PRESSED_COLOR, OPACITY, SHADOW);
	}

	@Override
	public String id() {
		return "keystrokes";
	}

	@Override
	public String name() {
		return "Keystrokes";
	}

	@Override
	public String description() {
		return "Teclas de movimiento, clics y CPS.";
	}

	@Override
	public HudPlacement defaultPlacement() {
		return new HudPlacement(false, HudAnchor.MIDDLE_LEFT, 4, 0, 1.0F);
	}

	@Override
	public List<Setting> settings() {
		return List.of(
			Setting.of(SHOW_MOUSE, "Botones del ratón"),
			Setting.of(SHOW_CPS, "Clics por segundo"),
			Setting.of(SHOW_SPACE, "Barra espaciadora"),
			Setting.of(TEXT_COLOR, "Color del texto"),
			Setting.of(PRESSED_COLOR, "Color al pulsar"),
			Setting.of(OPACITY, "Opacidad del fondo", "%"),
			Setting.of(SHADOW, "Sombra del texto"));
	}

	@Override
	public void update(Minecraft minecraft, boolean preview) {
		long now = System.currentTimeMillis();
		boolean leftDown = minecraft.options.attackKey.isPressed();
		boolean rightDown = minecraft.options.useKey.isPressed();
		if (leftDown && !leftWasDown) {
			left.click(now);
		}
		if (rightDown && !rightWasDown) {
			right.click(now);
		}
		leftWasDown = leftDown;
		rightWasDown = rightDown;
		leftCps = left.perSecond(now);
		rightCps = right.perSecond(now);
	}

	@Override
	public int width() {
		return WIDTH;
	}

	@Override
	public int height() {
		int height = 2 * KEY + GAP;
		if (ClientConfig.get(SHOW_MOUSE)) {
			height += GAP + KEY;
		}
		if (ClientConfig.get(SHOW_SPACE)) {
			height += GAP + SPACE_HEIGHT;
		}
		return height;
	}

	@Override
	public void render(Minecraft minecraft, boolean alignRight) {
		GameOptions options = minecraft.options;
		TextRenderer text = minecraft.textRenderer;
		key(text, options.forwardKey, KEY + GAP, 0, KEY, KEY);
		key(text, options.leftKey, 0, KEY + GAP, KEY, KEY);
		key(text, options.backKey, KEY + GAP, KEY + GAP, KEY, KEY);
		key(text, options.rightKey, 2 * (KEY + GAP), KEY + GAP, KEY, KEY);
		int y = 2 * (KEY + GAP);
		if (ClientConfig.get(SHOW_MOUSE)) {
			boolean cps = ClientConfig.get(SHOW_CPS);
			box(text, cps ? leftCps + " CPS" : "LMB", options.attackKey.isPressed(), 0, y, MOUSE_WIDTH, KEY);
			box(text, cps ? rightCps + " CPS" : "RMB", options.useKey.isPressed(), MOUSE_WIDTH + GAP, y, MOUSE_WIDTH, KEY);
			y += KEY + GAP;
		}
		if (ClientConfig.get(SHOW_SPACE)) {
			boolean pressed = options.jumpKey.isPressed();
			box(text, "", pressed, 0, y, WIDTH, SPACE_HEIGHT);
			int bar = pressed ? PRESSED_TEXT : OPAQUE | ClientConfig.get(TEXT_COLOR);
			GuiElement.fill(WIDTH / 2 - KEY / 2, y + SPACE_HEIGHT / 2, WIDTH / 2 + KEY / 2, y + SPACE_HEIGHT / 2 + 1, bar);
		}
	}

	private void key(TextRenderer text, KeyBinding binding, int x, int y, int width, int height) {
		String label = GameOptions.getKeyName(binding.getKeyCode());
		box(text, label.length() > 3 ? label.substring(0, 3) : label, binding.isPressed(), x, y, width, height);
	}

	private void box(TextRenderer text, String label, boolean pressed, int x, int y, int width, int height) {
		int background = pressed
			? PRESSED_ALPHA << 24 | ClientConfig.get(PRESSED_COLOR)
			: ClientConfig.get(OPACITY) * ALPHA_MAX / PERCENT << 24;
		GuiElement.fill(x, y, x + width, y + height, background);
		if (!label.isEmpty()) {
			int color = pressed ? PRESSED_TEXT : OPAQUE | ClientConfig.get(TEXT_COLOR);
			float textX = x + (width - text.getWidth(label)) / 2.0F;
			float textY = y + (height - TEXT_HEIGHT) / 2.0F;
			text.draw(label, textX, textY, color, ClientConfig.get(SHADOW) && !pressed);
		}
	}
}
