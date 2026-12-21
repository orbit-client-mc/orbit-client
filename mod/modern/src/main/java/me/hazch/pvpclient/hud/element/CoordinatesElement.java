package me.hazch.pvpclient.hud.element;

import java.util.ArrayList;
import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudAnchor;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.hud.HudFrame;
import me.hazch.pvpclient.core.hud.HudPlacement;
import me.hazch.pvpclient.core.hud.HudTextStyle;
import me.hazch.pvpclient.core.lang.ClientLang;
import me.hazch.pvpclient.core.module.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.level.biome.Biome;

/** Block coordinates, facing and biome. Lines are rebuilt only when one of them changes. */
public final class CoordinatesElement implements HudElement {

	static final Option.Bool SHOW_DIRECTION = HudElementOptions.COORDINATES_SHOW_DIRECTION;
	static final Option.Bool SHOW_BIOME = HudElementOptions.COORDINATES_SHOW_BIOME;
	static final Option.Bool SHOW_HEIGHT = HudElementOptions.COORDINATES_SHOW_HEIGHT;
	static final Option.Bool ONE_LINE = HudElementOptions.COORDINATES_ONE_LINE;
	static final Option.Bool VALUES_ONLY = HudElementOptions.COORDINATES_VALUES_ONLY;
	private static final HudFrame FRAME = HudFrame.of("hud", "coordinates", true);
	private static final HudTextStyle STYLE = HudTextStyle.of("hud", "coordinates", 0xFFFFFF);

	private List<String> lines = List.of("XYZ: 0 64 0");
	private int x = Integer.MIN_VALUE;
	private int y;
	private int z;
	private String facing = "";
	private String biome = "";
	private boolean direction;
	private boolean showBiome;
	private boolean showHeight;
	private boolean oneLine;
	private boolean valuesOnly;
	/** The language revision the lines were written in; they are written again when it changes. */
	private int langRevision = -1;
	private int width;
	private Holder<Biome> namedBiome;
	private int biomeRevision = -1;
	private String biomeName = "";

	public static List<Option<?>> options() {
		List<Option<?>> options = new ArrayList<>(FRAME.options());
		options.addAll(STYLE.options());
		options.add(SHOW_DIRECTION);
		options.add(SHOW_BIOME);
		options.add(SHOW_HEIGHT);
		options.add(ONE_LINE);
		options.add(VALUES_ONLY);
		return List.copyOf(options);
	}

	@Override
	public String id() {
		return "coordinates";
	}

	@Override
	public String name() {
		return "Coordenadas";
	}

	@Override
	public String description() {
		return "Posición, dirección y bioma.";
	}

	@Override
	public HudPlacement defaultPlacement() {
		return new HudPlacement(false, HudAnchor.TOP_LEFT, 4, 16, 1.0F);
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
			Setting.of(VALUES_ONLY, "Solo valores (sin etiquetas)"),
			Setting.of(SHOW_DIRECTION, "Dirección"),
			Setting.of(SHOW_BIOME, "Bioma"),
			Setting.of(SHOW_HEIGHT, "Altura (Y)"),
			Setting.of(ONE_LINE, "En una sola línea"));
	}

	@Override
	public void update(Minecraft minecraft, boolean preview) {
		LocalPlayer player = minecraft.player;
		boolean wantDirection = ClientConfig.get(SHOW_DIRECTION);
		boolean wantBiome = ClientConfig.get(SHOW_BIOME);
		boolean wantHeight = ClientConfig.get(SHOW_HEIGHT);
		boolean wantOneLine = ClientConfig.get(ONE_LINE);
		boolean wantValuesOnly = ClientConfig.get(VALUES_ONLY);
		if (player != null && minecraft.level != null) {
			int revision = ClientLang.revision();
			BlockPos pos = player.blockPosition();
			String heading = player.getDirection().name();
			String newFacing = wantValuesOnly ? Facing.name(heading) : Facing.label(heading);
			String newBiome = wantBiome ? biomeName(minecraft.level.getBiome(pos), revision) : "";
			if (pos.getX() != x || pos.getY() != y || pos.getZ() != z || !newFacing.equals(facing)
					|| !newBiome.equals(biome) || wantDirection != direction || wantBiome != showBiome
					|| wantHeight != showHeight || wantOneLine != oneLine || wantValuesOnly != valuesOnly
					|| revision != langRevision) {
				langRevision = revision;
				x = pos.getX();
				y = pos.getY();
				z = pos.getZ();
				facing = newFacing;
				biome = newBiome;
				direction = wantDirection;
				showBiome = wantBiome;
				showHeight = wantHeight;
				oneLine = wantOneLine;
				valuesOnly = wantValuesOnly;
				lines = CoordinatesText.lines(x, y, z, showHeight, direction ? facing : "", showBiome ? biome : "", oneLine,
					valuesOnly);
			}
		}
		width = STYLE.width(minecraft.font, lines);
	}

	/** The biome's name in the game's language, looked up again only when the biome or the language changes. */
	private String biomeName(Holder<Biome> holder, int revision) {
		if (holder != namedBiome || revision != biomeRevision) {
			namedBiome = holder;
			biomeRevision = revision;
			biomeName = holder.unwrapKey()
				.map(key -> Component.translatable(Util.makeDescriptionId("biome", key.identifier())).getString())
				.orElse("");
		}
		return biomeName;
	}

	@Override
	public int width() {
		return width;
	}

	@Override
	public int height() {
		return STYLE.height(lines);
	}

	@Override
	public void render(Minecraft minecraft, GuiGraphicsExtractor graphics, boolean alignRight) {
		STYLE.draw(graphics, minecraft.font, lines, width, alignRight);
	}
}
