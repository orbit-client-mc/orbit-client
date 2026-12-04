package me.hazch.pvpclient.hud.element;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudAnchor;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.hud.HudFrame;
import me.hazch.pvpclient.core.hud.HudPlacement;
import me.hazch.pvpclient.core.hud.HudTextStyle;
import me.hazch.pvpclient.core.module.Setting;
import me.hazch.pvpclient.hud.element.KeyPainter.Direction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.client.render.TextRenderer;

/**
 * W A S D, the mouse buttons with clicks per second and the space bar, lit while pressed and drawn in the chosen
 * {@link KeyStyle}. Letters follow the player's key bindings.
 */
public final class KeystrokesElement implements HudElement {

	static final Option.Choice<KeyStyle> KEY_STYLE =
		Option.choice("hud", "keystrokesStyle", KeyStyle.class, KeyStyle.FILLED);
	static final Option.Choice<KeyLabels> LABELS =
		Option.choice("hud", "keystrokesLabels", KeyLabels.class, KeyLabels.LETTERS);
	static final Option.IntRange KEY_SIZE = Option.intRange("hud", "keystrokesSize", 18, 30, 22);
	static final Option.Rgb KEY_COLOR = Option.rgb("hud", "keystrokesKeyColor", 0x000000);
	static final Option.Rgb OUTLINE_COLOR = Option.rgb("hud", "keystrokesOutlineColor", 0xFFFFFF);
	static final Option.Rgb PRESSED_TEXT_COLOR = Option.rgb("hud", "keystrokesPressedTextColor", 0x000000);
	static final Option.IntRange PRESSED_OPACITY = Option.intRange("hud", "keystrokesPressedOpacity", 0, 100, 75);
	static final Option.IntRange FADE = Option.intRange("hud", "keystrokesFade", 0, 500, 0);
	static final Option.Bool SHOW_MOUSE = Option.bool("hud", "keystrokesMouse", true);
	static final Option.Bool SHOW_CPS = Option.bool("hud", "keystrokesCps", true);
	static final Option.Bool SHOW_SPACE = Option.bool("hud", "keystrokesSpace", true);
	static final Option.Rgb PRESSED_COLOR = Option.rgb("hud", "keystrokesPressedColor", 0xFFFFFF);
	static final Option.IntRange OPACITY = Option.intRange("hud", "keystrokesOpacity", 0, 100, 45);
	static final Option.IntRange KEY_GAP = Option.intRange("hud", "keystrokesGap", 0, 6, 2);
	private static final HudFrame FRAME = HudFrame.of("hud", "keystrokes", false);
	private static final HudTextStyle STYLE = HudTextStyle.of("hud", "keystrokes", 0xFFFFFF, false);

	private static final int SPACE_HEIGHT = 12;
	private static final int TEXT_HEIGHT = 8;
	private static final int OPAQUE = 0xFF000000;
	private static final int MAX_LETTERS = 3;
	private static final float HALF = 0.5F;
	/** Four movement keys and two mouse buttons. */
	private static final int MAX_LABELS = 6;
	private static final String[] CPS_TEXTS = new String[100];

	/** The keys, in the order of their fades. */
	private enum Key {
		FORWARD, LEFT, BACK, RIGHT, ATTACK, USE, JUMP
	}

	private final KeyFade[] fades = Stream.generate(KeyFade::new).limit(Key.values().length).toArray(KeyFade[]::new);

	private final ClickCounter left = new ClickCounter();
	private final ClickCounter right = new ClickCounter();
	private boolean leftWasDown;
	private boolean rightWasDown;
	private int leftCps;
	private int rightCps;

	private final RectBatch rects = new RectBatch();
	private final String[] labelText = new String[MAX_LABELS];
	private final float[] labelLit = new float[MAX_LABELS];
	private final int[] labelRgb = new int[MAX_LABELS];
	/** x, y, width and height of each label's key. */
	private final int[] labelBox = new int[MAX_LABELS * 4];
	private int labelCount;

	public static List<Option<?>> options() {
		List<Option<?>> options = new ArrayList<>(FRAME.options());
		options.addAll(STYLE.options());
		options.addAll(List.of(SHOW_MOUSE, SHOW_CPS, SHOW_SPACE, PRESSED_COLOR, OPACITY, KEY_GAP, KEY_STYLE, LABELS,
			KEY_SIZE, KEY_COLOR, OUTLINE_COLOR, PRESSED_TEXT_COLOR, PRESSED_OPACITY, FADE));
		return List.copyOf(options);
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
	public HudFrame frame() {
		return FRAME;
	}

	@Override
	public List<Setting> generalSettings() {
		return FRAME.settingsWith(STYLE);
	}

	@Override
	public List<Setting> settings() {
		return List.of(
			Setting.of(KEY_STYLE, "Estilo de las teclas", KeyStyle::label),
			Setting.of(LABELS, "Teclas de movimiento", KeyLabels::label),
			Setting.of(KEY_SIZE, "Tamaño de cada tecla", "px"),
			Setting.of(KEY_GAP, "Separación entre teclas", "px"),
			Setting.of(KEY_COLOR, "Color de las teclas").shownWhen(() -> style().hasIdleFill()),
			Setting.of(OPACITY, "Opacidad de las teclas", "%").shownWhen(() -> style().hasIdleFill()),
			// With the rainbow on, the outline follows it.
			Setting.of(OUTLINE_COLOR, "Color del contorno")
				.shownWhen(() -> style() == KeyStyle.OUTLINE && !STYLE.isRainbow()),
			Setting.of(PRESSED_COLOR, "Color al pulsar"),
			Setting.of(PRESSED_OPACITY, "Opacidad al pulsar", "%").shownWhen(() -> style().hasFill()),
			Setting.of(PRESSED_TEXT_COLOR, "Color del texto al pulsar").shownWhen(() -> style().hasFill()),
			Setting.of(FADE, "Desvanecido al soltar", "ms"),
			Setting.of(SHOW_MOUSE, "Botones del ratón"),
			Setting.of(SHOW_CPS, "Clics por segundo").shownWhen(() -> ClientConfig.get(SHOW_MOUSE)),
			Setting.of(SHOW_SPACE, "Barra espaciadora"));
	}

	private static KeyStyle style() {
		return ClientConfig.get(KEY_STYLE);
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
		return keysWidth(ClientConfig.get(KEY_SIZE), ClientConfig.get(KEY_GAP));
	}

	@Override
	public int height() {
		int gap = ClientConfig.get(KEY_GAP);
		int size = ClientConfig.get(KEY_SIZE);
		int height = 2 * size + gap;
		if (ClientConfig.get(SHOW_MOUSE)) {
			height += gap + size;
		}
		if (ClientConfig.get(SHOW_SPACE)) {
			height += gap + SPACE_HEIGHT;
		}
		return height;
	}

	private static int keysWidth(int size, int gap) {
		return 3 * size + 2 * gap;
	}

	@Override
	public void render(Minecraft minecraft, boolean alignRight) {
		GameOptions options = minecraft.options;
		TextRenderer text = minecraft.textRenderer;
		int gap = ClientConfig.get(KEY_GAP);
		int size = ClientConfig.get(KEY_SIZE);
		int width = keysWidth(size, gap);
		int step = size + gap;
		long now = System.currentTimeMillis();
		// Every box, arrow and the space bar line first, in one draw; then the labels over them. A label stays inside its own
		// key, so drawing it after the other keys' boxes instead of before them changes nothing.
		labelCount = 0;
		movementKey(Key.FORWARD, options.forwardKey, Direction.UP, step, 0, size, now);
		movementKey(Key.LEFT, options.leftKey, Direction.LEFT, 0, step, size, now);
		movementKey(Key.BACK, options.backKey, Direction.DOWN, step, step, size, now);
		movementKey(Key.RIGHT, options.rightKey, Direction.RIGHT, 2 * step, step, size, now);
		int y = 2 * step;
		if (ClientConfig.get(SHOW_MOUSE)) {
			int mouseWidth = (width - gap) / 2;
			mouseKey(text, Key.ATTACK, options.attackKey, "LMB", leftCps, 0, y, mouseWidth, size, now);
			mouseKey(text, Key.USE, options.useKey, "RMB", rightCps, width - mouseWidth, y, mouseWidth, size, now);
			y += step;
		}
		if (ClientConfig.get(SHOW_SPACE)) {
			spaceBar(options.jumpKey, y, width, size, now);
		}
		rects.flush();
		for (int i = 0; i < labelCount; i++) {
			label(text, labelText[i], labelLit[i], labelRgb[i], labelBox[i * 4], labelBox[i * 4 + 1], labelBox[i * 4 + 2],
				labelBox[i * 4 + 3]);
			labelText[i] = null;
		}
	}

	private void movementKey(Key key, KeyBinding binding, Direction direction, int x, int y, int size, long now) {
		float lit = lit(key, binding, now);
		int labelY = y + box(rects, lit, x, y, size, size);
		int color = labelColor(lit, x, y);
		switch (ClientConfig.get(LABELS)) {
			case LETTERS -> {
				String name = GameOptions.getKeyName(binding.getKeyCode());
				String shown = name.length() > MAX_LETTERS ? name.substring(0, MAX_LETTERS) : name;
				addLabel(shown, lit, color, x, labelY, size, size);
			}
			case ARROWS -> KeyPainter.arrow(rects, direction, x + size / 2, labelY + size / 2, color);
			case HIDDEN -> {
			}
		}
	}

	private void mouseKey(TextRenderer text, Key key, KeyBinding binding, String button, int cps, int x, int y, int width,
			int height, long now) {
		float lit = lit(key, binding, now);
		int labelY = y + box(rects, lit, x, y, width, height);
		String shown = button;
		if (ClientConfig.get(SHOW_CPS)) {
			shown = cpsText(cps);
			// Small keys have room for the number only.
			if (text.getWidth(shown) > width) {
				shown = String.valueOf(cps);
			}
		}
		addLabel(shown, lit, labelColor(lit, x, y), x, labelY, width, height);
	}

	private void spaceBar(KeyBinding binding, int y, int width, int size, long now) {
		float lit = lit(Key.JUMP, binding, now);
		int barY = y + box(rects, lit, 0, y, width, SPACE_HEIGHT) + SPACE_HEIGHT / 2;
		rects.fill(width / 2 - size / 2, barY, width / 2 + size / 2, barY + 1, labelColor(lit, width / 2, y));
	}

	private void addLabel(String text, float lit, int color, int x, int y, int width, int height) {
		int i = labelCount++;
		labelText[i] = text;
		labelLit[i] = lit;
		labelRgb[i] = color;
		labelBox[i * 4] = x;
		labelBox[i * 4 + 1] = y;
		labelBox[i * 4 + 2] = width;
		labelBox[i * 4 + 3] = height;
	}

	/** "12 CPS", kept per number so that drawing it every frame makes no garbage. */
	private static String cpsText(int cps) {
		if (cps < 0 || cps >= CPS_TEXTS.length) {
			return cps + " CPS";
		}
		String shown = CPS_TEXTS[cps];
		if (shown == null) {
			shown = cps + " CPS";
			CPS_TEXTS[cps] = shown;
		}
		return shown;
	}

	private float lit(Key key, KeyBinding binding, long now) {
		return fades[key.ordinal()].amount(binding.isPressed(), now, ClientConfig.get(FADE));
	}

	/** Draws a key's box in the chosen style and returns how far down its label moves. */
	private static int box(RectBatch rects, float lit, int x, int y, int width, int height) {
		KeyStyle style = style();
		int pressed = KeyColors.withOpacity(ClientConfig.get(PRESSED_COLOR), ClientConfig.get(PRESSED_OPACITY));
		int idle = style.hasIdleFill()
			? KeyColors.withOpacity(ClientConfig.get(KEY_COLOR), ClientConfig.get(OPACITY))
			: KeyColors.withOpacity(ClientConfig.get(PRESSED_COLOR), 0);
		int outline = OPAQUE | (STYLE.isRainbow() ? STYLE.colorAt(x, y) : ClientConfig.get(OUTLINE_COLOR));
		return KeyPainter.box(rects, style, x, y, width, height, KeyColors.mix(idle, pressed, lit), outline, lit > HALF);
	}

	/** The text style's colour while the key is up, turning into the pressed one. */
	private static int labelColor(float lit, int x, int y) {
		Option.Rgb pressed = style().hasFill() ? PRESSED_TEXT_COLOR : PRESSED_COLOR;
		return KeyColors.mix(OPAQUE | STYLE.colorAt(x, y), OPAQUE | ClientConfig.get(pressed), lit);
	}

	private static void label(TextRenderer text, String label, float lit, int color, int x, int y, int width, int height) {
		float textX = x + (width - text.getWidth(label)) / 2.0F;
		float textY = y + (height - TEXT_HEIGHT) / 2.0F;
		text.draw(label, textX, textY, color, STYLE.shadow() && lit < HALF);
	}
}
