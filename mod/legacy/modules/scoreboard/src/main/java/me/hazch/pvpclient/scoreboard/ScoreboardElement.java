package me.hazch.pvpclient.scoreboard;

import java.util.ArrayList;
import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.ClientHud;
import me.hazch.pvpclient.core.hud.HudAnchor;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.hud.HudFrame;
import me.hazch.pvpclient.core.hud.HudPlacement;
import me.hazch.pvpclient.core.hud.HudTextStyle;
import me.hazch.pvpclient.core.hud.ModuleHudElement;
import me.hazch.pvpclient.core.module.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiElement;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.ScoreboardScore;
import net.minecraft.scoreboard.team.Team;
import net.minecraft.text.Formatting;

/**
 * The server's sidebar as a HUD element. While it is visible it replaces vanilla's (see {@code GameGuiMixin});
 * while hidden, vanilla draws as usual. Its content is rebuilt once per client tick, not every frame.
 */
public final class ScoreboardElement implements HudElement {

	private static final String KEY = "scoreboard.scoreboard";
	/** Vanilla's look by default (see {@link ScoreboardOptions}): black behind the rows, text without a shadow. */
	static final HudFrame FRAME = HudFrame.of(ScoreboardOptions.SECTION, "", ScoreboardOptions.VANILLA_BACKGROUND,
		ScoreboardOptions.VANILLA_OPACITY, ScoreboardOptions.VANILLA_PADDING);
	static final HudTextStyle TEXT = HudTextStyle.of(ScoreboardOptions.SECTION, "",
		ScoreboardOptions.VANILLA_TEXT_COLOR, ScoreboardOptions.VANILLA_TEXT_SHADOW);
	private static final int LINE = 9;
	private static final int PADDING = 2;
	private static final int TITLE_GAP = 1;
	/** Vanilla's slot for the sidebar; the next sixteen are one per team colour. */
	private static final int SIDEBAR_SLOT = 1;
	private static final int FIRST_TEAM_SLOT = 3;
	/** The title row is drawn a little darker than the rest, as in vanilla (0x60 against 0x50). */
	private static final int TITLE_SHADE = 0x10000000;
	private static final int MARGIN = 1;

	private record Row(String name, String score, int scoreWidth) {
	}

	private static ModuleHudElement registered;

	private final List<Row> rows = new ArrayList<>(SidebarRows.MAX);
	private String title = "";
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
		boolean covered = !preview && minecraft.options.playerListKey.isPressed();
		if (covered || !preview && ClientConfig.get(ScoreboardOptions.HIDDEN)) {
			clear();
			return;
		}
		int tick = minecraft.gui.getTicks();
		if (preview || preview != builtForPreview || tick != builtAtTick) {
			builtAtTick = tick;
			builtForPreview = preview;
			build(minecraft, preview);
		}
		measure(minecraft.textRenderer);
	}

	private void clear() {
		rows.clear();
		builtAtTick = -1;
		width = 0;
		height = 0;
	}

	private void build(Minecraft minecraft, boolean preview) {
		rows.clear();
		ScoreboardObjective objective = objective(minecraft);
		TextRenderer text = minecraft.textRenderer;
		if (objective == null) {
			if (preview) {
				title = Formatting.YELLOW + ScoreboardTexts.PREVIEW_TITLE.get();
				rows.add(row(text, ScoreboardTexts.PREVIEW_TEAM.get(), 3));
				rows.add(row(text, ScoreboardTexts.PREVIEW_KILLS.get(), 2));
				rows.add(row(text, ScoreboardTexts.PREVIEW_ADDRESS.get(), 1));
			}
			return;
		}
		title = objective.getDisplayName();
		Scoreboard scoreboard = objective.getScoreboard();
		for (ScoreboardScore score : SidebarRows.visible(scoreboard.getScores(objective), ScoreboardScore::getOwner)) {
			Team team = scoreboard.getTeamOfMember(score.getOwner());
			rows.add(row(text, Team.getMemberDisplayName(team, score.getOwner()), score.get()));
		}
	}

	private static Row row(TextRenderer text, String name, int score) {
		String shown = Formatting.RED.toString() + score;
		return new Row(name, shown, text.getWidth(shown));
	}

	/** The objective vanilla would show: the one for the player's team colour, else the plain sidebar one. */
	private static ScoreboardObjective objective(Minecraft minecraft) {
		if (minecraft.world == null || minecraft.player == null) {
			return null;
		}
		Scoreboard scoreboard = minecraft.world.getScoreboard();
		Team team = scoreboard.getTeamOfMember(minecraft.player.getName());
		if (team != null && team.getColor().getId() >= 0) {
			ScoreboardObjective forTeam = scoreboard.getDisplayObjective(FIRST_TEAM_SLOT + team.getColor().getId());
			if (forTeam != null) {
				return forTeam;
			}
		}
		return scoreboard.getDisplayObjective(SIDEBAR_SLOT);
	}

	private void measure(TextRenderer text) {
		if (rows.isEmpty()) {
			width = 0;
			height = 0;
			return;
		}
		boolean numbers = ClientConfig.get(ScoreboardOptions.NUMBERS);
		boolean showTitle = ClientConfig.get(ScoreboardOptions.TITLE);
		titleWidth = showTitle ? text.getWidth(title) : 0;
		int widest = titleWidth;
		int separator = numbers ? text.getWidth(": ") : 0;
		for (int i = 0; i < rows.size(); i++) {
			Row row = rows.get(i);
			widest = Math.max(widest, text.getWidth(row.name()) + (numbers ? separator + row.scoreWidth() : 0));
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
	public void render(Minecraft minecraft, boolean alignRight) {
		if (rows.isEmpty()) {
			return;
		}
		TextRenderer text = minecraft.textRenderer;
		// Names the server colours keep their colour; the style's is for the rest.
		HudTextStyle style = TEXT;
		int y = 0;
		if (ClientConfig.get(ScoreboardOptions.TITLE)) {
			if (FRAME.hasBackground()) {
				int around = FRAME.padding();
				GuiElement.fill(-around, -around, width + around, LINE, TITLE_SHADE);
			}
			style.drawText(text, title, (width - titleWidth) / 2, 0, HudTextStyle.STYLED);
			y = LINE + TITLE_GAP;
		}
		boolean numbers = ClientConfig.get(ScoreboardOptions.NUMBERS);
		for (int i = 0; i < rows.size(); i++) {
			Row row = rows.get(i);
			style.drawText(text, row.name(), PADDING, y, HudTextStyle.STYLED);
			if (numbers) {
				style.drawText(text, row.score(), width - PADDING - row.scoreWidth(), y, HudTextStyle.STYLED);
			}
			y += LINE;
		}
	}
}
