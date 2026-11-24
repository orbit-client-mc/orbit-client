package me.hazch.pvpclient.hud.element;

import java.util.ArrayList;
import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudAnchor;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.hud.HudPlacement;
import me.hazch.pvpclient.core.hud.HudTextStyle;
import me.hazch.pvpclient.core.module.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;

/** Block coordinates, facing and biome. Lines are rebuilt only when one of them changes. */
public final class CoordinatesElement implements HudElement {

	static final Option.Bool SHOW_DIRECTION = Option.bool("hud", "coordinatesDirection", true);
	static final Option.Bool SHOW_BIOME = Option.bool("hud", "coordinatesBiome", true);
	private static final HudTextStyle STYLE = HudTextStyle.of("hud", "coordinates", 0xFFFFFF, true);

	private List<String> lines = List.of("XYZ: 0 64 0");
	private int x = Integer.MIN_VALUE;
	private int y;
	private int z;
	private String facing = "";
	private String biome = "";
	private boolean direction;
	private boolean showBiome;
	private int width;

	public static List<Option<?>> options() {
		List<Option<?>> options = new ArrayList<>(STYLE.options());
		options.add(SHOW_DIRECTION);
		options.add(SHOW_BIOME);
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
	public List<Setting> settings() {
		List<Setting> settings = new ArrayList<>();
		settings.add(Setting.of(SHOW_DIRECTION, "Dirección"));
		settings.add(Setting.of(SHOW_BIOME, "Bioma"));
		settings.addAll(STYLE.settings());
		return List.copyOf(settings);
	}

	@Override
	public void update(Minecraft minecraft, boolean preview) {
		PlayerEntity player = minecraft.player;
		boolean wantDirection = ClientConfig.get(SHOW_DIRECTION);
		boolean wantBiome = ClientConfig.get(SHOW_BIOME);
		if (player != null && minecraft.world != null) {
			BlockPos pos = new BlockPos(player);
			String newFacing = Facing.label(player.getHorizontalFacing().name());
			String newBiome = wantBiome ? minecraft.world.getBiome(pos).name : "";
			if (pos.getX() != x || pos.getY() != y || pos.getZ() != z || !newFacing.equals(facing)
					|| !newBiome.equals(biome) || wantDirection != direction || wantBiome != showBiome) {
				x = pos.getX();
				y = pos.getY();
				z = pos.getZ();
				facing = newFacing;
				biome = newBiome;
				direction = wantDirection;
				showBiome = wantBiome;
				lines = build();
			}
		}
		width = STYLE.width(minecraft.textRenderer, lines);
	}

	private List<String> build() {
		List<String> built = new ArrayList<>(3);
		built.add("XYZ: " + x + " " + y + " " + z);
		if (direction) {
			built.add(facing);
		}
		if (showBiome) {
			built.add("Bioma: " + biome);
		}
		return List.copyOf(built);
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
	public void render(Minecraft minecraft, boolean alignRight) {
		STYLE.draw(minecraft.textRenderer, lines, width, alignRight);
	}
}
