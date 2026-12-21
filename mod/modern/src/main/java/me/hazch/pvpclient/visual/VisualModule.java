package me.hazch.pvpclient.visual;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.FeatureKey;
import me.hazch.pvpclient.core.module.Setting;
import me.hazch.pvpclient.visual.crosshair.CrosshairStyle;
import me.hazch.pvpclient.visual.freelook.Freelook;
import me.hazch.pvpclient.visual.freelook.FreelookMode;
import me.hazch.pvpclient.visual.outline.BlockOutline;
import me.hazch.pvpclient.visual.zoom.Zoom;

/**
 * The cards that change how the game looks: long tooltips, zoom, freelook, fog, block outline, crosshair and fewer
 * screen distractions. All visual and local: nothing here changes what is sent to the server.
 */
public final class VisualModule implements ClientModule {

	private static final FeatureCategory VISUAL = FeatureCategory.VISUAL;

	@Override
	public String id() {
		return "visual";
	}

	@Override
	public List<Option<?>> options() {
		return ModernVisualOptions.ALL;
	}

	@Override
	public List<Feature> features() {
		return List.of(
			Feature.toggle("tooltipScroll", "Tooltips largos",
				"Si la descripción de un ítem no cabe, empieza por arriba y se desplaza con la rueda.",
				VISUAL, ModernVisualOptions.TOOLTIP_SCROLL),
			zoom(), freelook(), fog(), outline(), crosshair(), distractions());
	}

	private static Feature zoom() {
		return Feature.key("zoom", "Zoom", "Mantén la tecla para acercar; la rueda ajusta el aumento.", VISUAL,
				Zoom::keyName)
			.withSettings(
				Setting.of(VisualOptions.ZOOM_FACTOR, "Aumento", "x"),
				Setting.of(VisualOptions.ZOOM_SMOOTH, "Animación suave"),
				Setting.of(VisualOptions.ZOOM_SCROLL, "Rueda ajusta el zoom"),
				Setting.of(VisualOptions.ZOOM_SENSITIVITY, "Menos sensibilidad con zoom"),
				Setting.of(VisualOptions.ZOOM_CINEMATIC, "Cámara cinematográfica"))
			.withKeys(new FeatureKey("zoom", "Zoom", Zoom::binding));
	}

	private static Feature freelook() {
		return Feature.toggle("freelook", "Freelook", "Mira alrededor en tercera persona sin girar a tu personaje.",
				VISUAL, VisualOptions.FREELOOK)
			.markedAsAdvantage()
			.withSettings(
				Setting.of(VisualOptions.FREELOOK_MODE, "Modo", FreelookMode::label),
				Setting.of(VisualOptions.FREELOOK_INVERT_PITCH, "Invertir eje vertical"))
			.withKeys(new FeatureKey("freelook", "Freelook", Freelook::binding));
	}

	private static Feature fog() {
		return Feature.toggle("fog", "Niebla",
				"Distancia de la niebla. Agua, lava y ceguera solo cambian con «Sin niebla».", VISUAL, VisualOptions.FOG)
			.withSettings(
				Setting.of(VisualOptions.FOG_NONE, "[Ventaja] Sin niebla"),
				Setting.of(VisualOptions.FOG_START, "Empieza a", "% de la distancia"),
				Setting.of(VisualOptions.FOG_END, "Es total a", "% de la distancia"));
	}

	private static Feature outline() {
		return Feature.toggle("outline", "Contorno de bloque",
				"Color, grosor y relleno del contorno del bloque al que miras.", VISUAL, VisualOptions.OUTLINE)
			.withSettings(
				Setting.of(VisualOptions.OUTLINE_COLOR, "Color"),
				Setting.of(VisualOptions.OUTLINE_OPACITY, "Opacidad", "%"),
				Setting.of(VisualOptions.OUTLINE_WIDTH, "Grosor", "px"),
				Setting.of(VisualOptions.OUTLINE_RAINBOW, "Colores en ciclo"),
				Setting.of(VisualOptions.OUTLINE_FILL, "Relleno (0 = sin relleno)", "%"));
	}

	private static Feature crosshair() {
		return Feature.toggle("crosshair", "Mira personalizada", "Forma, tamaño, color y contorno de la mira.", VISUAL,
				VisualOptions.CROSSHAIR)
			.withSettings(
				Setting.of(VisualOptions.CROSSHAIR_STYLE, "Forma", CrosshairStyle::label),
				Setting.of(VisualOptions.CROSSHAIR_SIZE, "Tamaño", "px"),
				Setting.of(VisualOptions.CROSSHAIR_THICKNESS, "Grosor", "px"),
				Setting.of(VisualOptions.CROSSHAIR_GAP, "Separación del centro", "px"),
				Setting.of(VisualOptions.CROSSHAIR_COLOR, "Color"),
				Setting.of(VisualOptions.CROSSHAIR_OPACITY, "Opacidad", "%"),
				Setting.of(VisualOptions.CROSSHAIR_OUTLINE, "Contorno oscuro"),
				Setting.of(VisualOptions.CROSSHAIR_ON_PLAYER, "Otro color al apuntar a un jugador"),
				Setting.of(VisualOptions.CROSSHAIR_PLAYER_COLOR, "Color al apuntar a un jugador"));
	}

	/** The damage tilt and the vignette are left out: 26.x has them in its own Accessibility and Video settings. */
	private static Feature distractions() {
		return Feature.toggle("distractions", "Menos distracciones",
				"Quita el velo de agua, el efecto de portal y la calabaza, y baja el fuego que tapa la pantalla.", VISUAL,
				VisualOptions.DISTRACTIONS)
			.withSettings(
				Setting.of(VisualOptions.HIDE_WATER_OVERLAY, "Sin velo de agua"),
				Setting.of(VisualOptions.HIDE_PORTAL_OVERLAY, "Sin efecto de portal"),
				Setting.of(VisualOptions.HIDE_PUMPKIN, "[Ventaja] Sin calabaza en la cara"),
				Setting.of(VisualOptions.FIRE_LEVEL, "Altura del fuego (0 = oculto)", "%"));
	}

	@Override
	public void initialize() {
		Zoom.install();
		Freelook.install();
		BlockOutline.install();
	}
}
