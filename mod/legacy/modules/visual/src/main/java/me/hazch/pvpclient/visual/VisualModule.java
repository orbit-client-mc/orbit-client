package me.hazch.pvpclient.visual;

import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.FeatureKey;
import me.hazch.pvpclient.core.module.Setting;
import me.hazch.pvpclient.core.render.LabelScaling;
import me.hazch.pvpclient.visual.animation.UseSwing;
import me.hazch.pvpclient.visual.bench.Bench;
import me.hazch.pvpclient.visual.crosshair.CrosshairStyle;
import me.hazch.pvpclient.visual.freelook.Freelook;
import me.hazch.pvpclient.visual.freelook.FreelookMode;
import me.hazch.pvpclient.visual.post.FocusMode;
import me.hazch.pvpclient.visual.text.LabelZoom;
import me.hazch.pvpclient.visual.texture.AnisotropyLevel;
import me.hazch.pvpclient.visual.zoom.Zoom;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * How the game looks and feels: 1.7 animations, smooth zoom, freelook, screen effects (colour grading, motion
 * blur, FXAA, sharpening, bloom), anisotropic filtering, readable labels, fog, block outline, crosshair and fewer screen
 * distractions. All visual and local: nothing here changes what is sent to the server.
 */
public final class VisualModule implements ClientModule {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Visual");

	@Override
	public String id() {
		return "visual";
	}

	@Override
	public List<Option<?>> options() {
		return LegacyVisualOptions.ALL;
	}

	@Override
	public List<Feature> features() {
		FeatureCategory visual = FeatureCategory.VISUAL;
		return List.of(
			Feature.toggle("oldAnimations", "Animaciones 1.7",
				"Block-hit, comer y arco sin cortar el swing, como en 1.7. Solo lo ves tú.", visual,
				LegacyVisualOptions.OLD_ANIMATIONS)
				.withSettings(
					Setting.of(LegacyVisualOptions.OLD_BLOCK_HIT, "Block-hit"),
					Setting.of(LegacyVisualOptions.OLD_EATING, "Comer y beber"),
					Setting.of(LegacyVisualOptions.OLD_BOW, "Arco"),
					Setting.of(LegacyVisualOptions.OLD_SWING_WHILE_USING, "Swing al usar sobre un bloque"),
					Setting.of(LegacyVisualOptions.OLD_ARMOR_DAMAGE, "Armadura roja al recibir daño")),
			Feature.key("zoom", "Zoom",
				"Mantén la tecla para acercar; la rueda ajusta el aumento.", visual, Zoom::keyName)
				.withSettings(
					Setting.of(VisualOptions.ZOOM_FACTOR, "Aumento", "x"),
					Setting.of(VisualOptions.ZOOM_SMOOTH, "Animación suave"),
					Setting.of(VisualOptions.ZOOM_SCROLL, "Rueda ajusta el zoom"),
					Setting.of(VisualOptions.ZOOM_SENSITIVITY, "Menos sensibilidad con zoom"),
					Setting.of(VisualOptions.ZOOM_CINEMATIC, "Cámara cinematográfica"))
				.withKeys(new FeatureKey("zoom", "Zoom", Zoom::binding)),
			Feature.toggle("freelook", "Freelook",
				"Mira alrededor en tercera persona sin girar a tu personaje.", visual,
				VisualOptions.FREELOOK)
				.markedAsAdvantage()
				.withSettings(
					Setting.of(VisualOptions.FREELOOK_MODE, "Modo", FreelookMode::label),
					Setting.of(VisualOptions.FREELOOK_INVERT_PITCH, "Invertir eje vertical"))
				.withKeys(new FeatureKey("freelook", "Freelook", Freelook::binding)),
			Feature.toggle("grade", "Color y tono",
				"Brillo, contraste, saturación, temperatura y más sobre toda la imagen.", visual, LegacyVisualOptions.GRADE)
				.withSettings(
					Setting.of(LegacyVisualOptions.GRADE_BRIGHTNESS, "Brillo", "%"),
					Setting.of(LegacyVisualOptions.GRADE_CONTRAST, "Contraste", "%"),
					Setting.of(LegacyVisualOptions.GRADE_GAMMA, "Gamma", "%"),
					Setting.of(LegacyVisualOptions.GRADE_SATURATION, "Saturación", "%"),
					Setting.of(LegacyVisualOptions.GRADE_VIBRANCE, "Vibración", "%"),
					Setting.of(LegacyVisualOptions.GRADE_TEMPERATURE, "Temperatura (frío a cálido)", "%"),
					Setting.of(LegacyVisualOptions.GRADE_TINT, "Matiz (verde a magenta)", "%")),
			Feature.toggle("motionBlur", "Motion blur",
				"Deja una estela al mover la cámara; se ve igual a cualquier FPS.", visual,
				LegacyVisualOptions.MOTION_BLUR)
				.withSettings(Setting.of(LegacyVisualOptions.MOTION_BLUR_STRENGTH, "Intensidad", "%")),
			Feature.toggle("fxaa", "Antialiasing (FXAA)", "Suaviza los bordes dentados del mundo con un coste mínimo.",
				visual, LegacyVisualOptions.FXAA),
			Feature.toggle("sharpen", "Nitidez (CAS)", "Recupera el detalle de las texturas sin halos en los bordes.",
				visual, LegacyVisualOptions.SHARPEN)
				.withSettings(Setting.of(LegacyVisualOptions.SHARPEN_STRENGTH, "Intensidad", "%")),
			Feature.toggle("bloom", "Bloom", "Un brillo suave alrededor de las zonas más claras.", visual,
				LegacyVisualOptions.BLOOM)
				.withSettings(
					Setting.of(LegacyVisualOptions.BLOOM_INTENSITY, "Intensidad", "%"),
					Setting.of(LegacyVisualOptions.BLOOM_THRESHOLD, "Umbral de brillo", "%")),
			Feature.toggle("effectsWithPack", "Tus efectos con shader packs",
				"Tus efectos de imagen siguen sobre el shader pack. Apagado, manda el pack y ganas FPS.", visual,
				LegacyVisualOptions.EFFECTS_WITH_PACK),
			Feature.toggle("shadowReuse", "Reutilizar sombras del shader",
				"Sombras del pack cada pocos frames: más FPS, pero las que se mueven van con retraso.",
				visual, LegacyVisualOptions.SHADOW_REUSE)
				.withSettings(Setting.of(LegacyVisualOptions.SHADOW_REUSE_FRAMES, "Fotogramas entre dibujados", "fotogramas")),
			Feature.toggle("anisotropy", "Filtrado anisotrópico",
				"Suelo nítido a lo lejos. Necesita mipmaps (Ajustes de vídeo).", visual, LegacyVisualOptions.ANISOTROPY)
				.withSettings(Setting.of(LegacyVisualOptions.ANISOTROPY_LEVEL, "Nivel", AnisotropyLevel::label)),
			Feature.toggle("legibleLabels", "Texto legible a distancia",
				"Nametags y hologramas crecen un poco con la distancia y su letra se suaviza.", visual,
				LegacyVisualOptions.LEGIBLE_LABELS)
				.withSettings(
					Setting.of(LegacyVisualOptions.LABEL_START, "Crecer desde", "bloques"),
					Setting.of(LegacyVisualOptions.LABEL_MAX, "Aumento máximo", "%"),
					Setting.of(LegacyVisualOptions.FONT_SMOOTH, "Suavizar la fuente")),
			Feature.toggle("ssao", "Oclusión ambiental (SSAO)",
				"Sombras suaves en esquinas y rincones. Cuesta FPS; la mano no se oscurece.",
				visual, LegacyVisualOptions.SSAO)
				.withSettings(
					Setting.of(LegacyVisualOptions.SSAO_INTENSITY, "Intensidad", "%"),
					Setting.of(LegacyVisualOptions.SSAO_RADIUS, "Alcance (décimas de bloque)", ""),
					Setting.of(LegacyVisualOptions.SSAO_SAMPLES, "Calidad (muestras)", "")),
			Feature.toggle("dof", "Profundidad de campo",
				"Desenfoca lo que está lejos o cerca del foco. Cuesta FPS y estorba en PvP.", visual, LegacyVisualOptions.DOF)
				.withSettings(
					Setting.of(LegacyVisualOptions.DOF_FOCUS, "Enfoque", FocusMode::label),
					Setting.of(LegacyVisualOptions.DOF_DISTANCE, "Distancia fija", "bloques"),
					Setting.of(LegacyVisualOptions.DOF_STRENGTH, "Intensidad", "%"),
					Setting.of(LegacyVisualOptions.DOF_RADIUS, "Desenfoque máximo", "px"),
					Setting.of(LegacyVisualOptions.DOF_SPEED, "Velocidad del enfoque", "%"),
					Setting.of(LegacyVisualOptions.DOF_SAMPLES, "Calidad (muestras)", "")),
			Feature.toggle("fog", "Niebla",
				"Distancia de la niebla. Agua, lava y ceguera solo cambian con «Sin niebla».",
				visual,
				VisualOptions.FOG)
				.withSettings(
					Setting.of(VisualOptions.FOG_NONE, "[Ventaja] Sin niebla"),
					Setting.of(VisualOptions.FOG_START, "Empieza a", "% de la distancia"),
					Setting.of(VisualOptions.FOG_END, "Es total a", "% de la distancia")),
			Feature.toggle("outline", "Contorno de bloque",
				"Color, grosor y relleno del contorno del bloque al que miras.", visual, VisualOptions.OUTLINE)
				.withSettings(
					Setting.of(VisualOptions.OUTLINE_COLOR, "Color"),
					Setting.of(VisualOptions.OUTLINE_OPACITY, "Opacidad", "%"),
					Setting.of(VisualOptions.OUTLINE_WIDTH, "Grosor", "px"),
					Setting.of(VisualOptions.OUTLINE_RAINBOW, "Colores en ciclo"),
					Setting.of(VisualOptions.OUTLINE_FILL, "Relleno (0 = sin relleno)", "%")),
			Feature.toggle("crosshair", "Mira personalizada", "Forma, tamaño, color y contorno de la mira.", visual,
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
					Setting.of(VisualOptions.CROSSHAIR_PLAYER_COLOR, "Color al apuntar a un jugador")),
			Feature.toggle("distractions", "Menos distracciones",
				"Quita o reduce la sacudida al recibir daño, la viñeta y los efectos que tapan la pantalla.", visual,
				VisualOptions.DISTRACTIONS)
				.withSettings(
					Setting.of(LegacyVisualOptions.HURT_SHAKE, "Sacudida al recibir daño", "%"),
					Setting.of(LegacyVisualOptions.HIDE_VIGNETTE, "Sin viñeta"),
					Setting.of(VisualOptions.HIDE_WATER_OVERLAY, "Sin velo de agua"),
					Setting.of(VisualOptions.HIDE_PORTAL_OVERLAY, "Sin efecto de portal"),
					Setting.of(VisualOptions.HIDE_PUMPKIN, "[Ventaja] Sin calabaza en la cara"),
					Setting.of(VisualOptions.FIRE_LEVEL, "Altura del fuego (0 = oculto)", "%")));
	}

	@Override
	public void initialize() {
		Zoom.install();
		Freelook.install();
		LabelScaling.install(LabelZoom::configured);
		MinecraftClientEvents.TICK_END.register(UseSwing::tick);
		Bench.install();
		LOGGER.info("Visual active: oldAnimations={}, motionBlur={}, fxaa={}, sharpen={}, bloom={}, anisotropy={}",
			ClientConfig.get(LegacyVisualOptions.OLD_ANIMATIONS), ClientConfig.get(LegacyVisualOptions.MOTION_BLUR),
			ClientConfig.get(LegacyVisualOptions.FXAA), ClientConfig.get(LegacyVisualOptions.SHARPEN),
			ClientConfig.get(LegacyVisualOptions.BLOOM), ClientConfig.get(LegacyVisualOptions.ANISOTROPY));
	}
}
