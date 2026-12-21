package me.hazch.pvpclient.scoreboard;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.ClientHud;
import me.hazch.pvpclient.core.hud.HudAnchor;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.hud.HudFrame;
import me.hazch.pvpclient.core.hud.HudPlacement;
import me.hazch.pvpclient.core.hud.HudTextStyle;
import me.hazch.pvpclient.core.hud.ModuleHudElement;
import me.hazch.pvpclient.core.lang.LangText;
import me.hazch.pvpclient.core.module.Setting;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.TeamColor;

/**
 * The server's sidebar as a HUD element. While it is visible it replaces vanilla's (see {@link #skipsVanilla});
 * while hidden, vanilla draws as usual. Its content is rebuilt once per client tick, not every frame. Names, scores
 * and the title keep the server's styling and number formats; the style's colour is for unstyled text.
 */
public final class ScoreboardElement implements HudElement {

	/** Its key in the HUD layout: the module id and the element id. */
	static final String KEY = "scoreboard.scoreboard";
	/** Vanilla's look by default (see {@link ScoreboardOptions}): black behind the rows, text without a shadow. */
	static final HudFrame FRAME = HudFrame.of(ScoreboardOptions.SECTION, "", ScoreboardOptions.VANILLA_BACKGROUND,
		ScoreboardOptions.VANILLA_OPACITY, ScoreboardOptions.VANILLA_PADDING);
	static final HudTextStyle TEXT = HudTextStyle.of(ScoreboardOptions.SECTION, "",
		ScoreboardOptions.VANILLA_TEXT_COLOR, ScoreboardOptions.VANILLA_TEXT_SHADOW);
	private static final int LINE = 9;
	private static final int PADDING = 2;
	private static final int TITLE_GAP = 1;
	/** The title row is drawn a little darker than the rest, as in vanilla. */
	private static final int TITLE_SHADE = 0x10000000;
	private static final int MARGIN = 1;
	private static final int OPAQUE = 0xFF000000;
	private static final String SEPARATOR = ": ";
	private static final int PREVIEW_TEAM_SCORE = 3;
	private static final int PREVIEW_KILLS_SCORE = 2;
	private static final int PREVIEW_ADDRESS_SCORE = 1;

	/** A line; {@code scoreWidth} is 0 when the server's number format leaves the score blank. */
	private record Row(Component name, int nameWidth, Component score, int scoreWidth) {
	}

	private static ModuleHudElement registered;

	private final List<Row> rows = new ArrayList<>(SidebarRows.MAX);
	private Component title = Component.empty();
	private int titleWidth;
	private int builtAtTick = -1;
	private boolean builtForPreview;
	private int width;
	private int height;

	/** Whether our sidebar is switched on in the HUD layout, so vanilla's must not be drawn. */
	public static boolean replacesVanilla() {
		if (registered == null) {
			registered = ClientHud.find(KEY).orElse(null);
		}
		return registered != null && ClientHud.placement(registered).visible();
	}

	/**
	 * Whether vanilla's sidebar is left out this frame: hidden, or replaced by ours. With F3 open the HUD elements
	 * are not drawn, so vanilla's stays then.
	 */
	public static boolean skipsVanilla(Minecraft minecraft) {
		return ClientConfig.get(ScoreboardOptions.HIDDEN)
			|| !minecraft.getDebugOverlay().showDebugScreen() && replacesVanilla();
	}

	/** The box and text options this element declares; the module registers them with {@link ScoreboardOptions#ALL}. */
	public static List<Option<?>> options() {
		List<Option<?>> options = new ArrayList<>(FRAME.options());
		options.addAll(TEXT.options());
		return List.copyOf(options);
	}

	@Override
	public String id() {
		return "scoreboard";
	}

	@Override
	public String name() {
		return "Scoreboard";
	}

	@Override
	public String description() {
		return "El scoreboard del servidor, para moverlo y ajustarlo.";
	}

	@Override
	public HudPlacement defaultPlacement() {
		return new HudPlacement(false, HudAnchor.MIDDLE_RIGHT, -MARGIN, 0, 1.0F);
	}

	@Override
	public HudFrame frame() {
		return FRAME;
	}

	@Override
	public List<Setting> generalSettings() {
		return FRAME.settingsWith(TEXT);
	}

	@Override
	public List<Setting> settings() {
		return List.of(
			Setting.of(ScoreboardOptions.NUMBERS, "Números rojos"),
			Setting.of(ScoreboardOptions.TITLE, "Título"));
	}

	@Override
	public void update(Minecraft minecraft, boolean preview) {
		// This element is drawn after vanilla's HUD, so it would cover the player list; step aside while it is up.
		boolean covered = !preview && minecraft.options.keyPlayerList.isDown();
		if (covered || !preview && ClientConfig.get(ScoreboardOptions.HIDDEN)) {
			clear();
			return;
		}
		int tick = minecraft.gui.hud.getGuiTicks();
		if (preview || builtForPreview || tick != builtAtTick) {
			builtAtTick = tick;
			builtForPreview = preview;
			build(minecraft, preview);
		}
		measure(minecraft.font);
	}

	private void clear() {
		rows.clear();
		builtAtTick = -1;
		width = 0;
		height = 0;
	}

	private void build(Minecraft minecraft, boolean preview) {
		rows.clear();
		Font font = minecraft.font;
		Objective objective = objective(minecraft);
		if (objective == null) {
			if (preview) {
				setTitle(font, Component.literal(ScoreboardTexts.PREVIEW_TITLE.get()).withStyle(ChatFormatting.YELLOW));
				addSample(font, ScoreboardTexts.PREVIEW_TEAM, PREVIEW_TEAM_SCORE);
				addSample(font, ScoreboardTexts.PREVIEW_KILLS, PREVIEW_KILLS_SCORE);
				addSample(font, ScoreboardTexts.PREVIEW_ADDRESS, PREVIEW_ADDRESS_SCORE);
			}
			return;
		}
		setTitle(font, objective.getDisplayName());
		Scoreboard scoreboard = objective.getScoreboard();
		NumberFormat format = objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
		for (PlayerScoreEntry score : SidebarRows.ranked(scoreboard.listPlayerScores(objective),
				PlayerScoreEntry::owner, PlayerScoreEntry::value)) {
			PlayerTeam team = scoreboard.getPlayersTeam(score.owner());
			addRow(font, PlayerTeam.formatNameForTeam(team, score.ownerName()), score.formatValue(format));
		}
	}

	private void setTitle(Font font, Component text) {
		title = text;
		titleWidth = font.width(text);
	}

	private void addSample(Font font, LangText text, int score) {
		addRow(font, Component.literal(text.get()), StyledFormat.SIDEBAR_DEFAULT.format(score));
	}

	private void addRow(Font font, Component name, Component score) {
		rows.add(new Row(name, font.width(name), score, font.width(score)));
	}

	/** The objective vanilla would show: the one for the player's team colour, else the plain sidebar one. */
	private static Objective objective(Minecraft minecraft) {
		if (minecraft.level == null || minecraft.player == null) {
			return null;
		}
		Scoreboard scoreboard = minecraft.level.getScoreboard();
		PlayerTeam team = scoreboard.getPlayersTeam(minecraft.player.getScoreboardName());
		Optional<TeamColor> color = team == null ? Optional.empty() : team.getColor();
		if (color.isPresent()) {
			Objective forTeam = scoreboard.getDisplayObjective(color.get().displaySlot());
			if (forTeam != null) {
				return forTeam;
			}
		}
		return scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
	}

	private void measure(Font font) {
		if (rows.isEmpty()) {
			width = 0;
			height = 0;
			return;
		}
		boolean numbers = ClientConfig.get(ScoreboardOptions.NUMBERS);
		boolean showTitle = ClientConfig.get(ScoreboardOptions.TITLE);
		int widest = showTitle ? titleWidth : 0;
		int separator = font.width(SEPARATOR);
		for (int i = 0; i < rows.size(); i++) {
			Row row = rows.get(i);
			boolean hasScore = numbers && row.scoreWidth() > 0;
			widest = Math.max(widest, row.nameWidth() + (hasScore ? separator + row.scoreWidth() : 0));
		}
		width = widest + 2 * PADDING;
		height = rows.size() * LINE + (showTitle ? LINE + TITLE_GAP : 0);
	}

	@Override
	public int width() {
		return width;
	}

	@Override
	public int height() {
		return height;
	}

	@Override
	public void render(Minecraft minecraft, GuiGraphicsExtractor graphics, boolean alignRight) {
		if (rows.isEmpty()) {
			return;
		}
		Font font = minecraft.font;
		int y = 0;
		if (ClientConfig.get(ScoreboardOptions.TITLE)) {
			if (FRAME.hasBackground()) {
				int around = FRAME.padding();
				graphics.fill(-around, -around, width + around, LINE, TITLE_SHADE);
			}
			draw(graphics, font, title, (width - titleWidth) / 2, 0);
			y = LINE + TITLE_GAP;
		}
		boolean numbers = ClientConfig.get(ScoreboardOptions.NUMBERS);
		for (int i = 0; i < rows.size(); i++) {
			Row row = rows.get(i);
			draw(graphics, font, row.name(), PADDING, y);
			if (numbers && row.scoreWidth() > 0) {
				draw(graphics, font, row.score(), width - PADDING - row.scoreWidth(), y);
			}
			y += LINE;
		}
	}

	/** Text the server styled keeps its colours; the style's colour (rainbow included) is for the rest. */
	private static void draw(GuiGraphicsExtractor graphics, Font font, Component text, int x, int y) {
		graphics.text(font, text, x, y, OPAQUE | TEXT.colorAt(x, y), TEXT.shadow());
	}
}
