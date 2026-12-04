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
		return VisualOptions.ALL;
	}

	@Override
	public List<Feature> features() {
		FeatureCategory visual = FeatureCategory.VISUAL;
		return List.of(
			Feature.toggle("oldAnimations", "Animaciones 1.7",
				"Block-hit, comer y arco sin cortar el swing, como en 1.7. Solo lo ves tú.", visual,
				VisualOptions.OLD_ANIMATIONS)
				.withSettings(
					Setting.of(VisualOptions.OLD_BLOCK_HIT, "Block-hit"),
					Setting.of(VisualOptions.OLD_EATING, "Comer y beber"),
					Setting.of(VisualOptions.OLD_BOW, "Arco"),
					Setting.of(VisualOptions.OLD_SWING_WHILE_USING, "Swing al usar sobre un bloque"),
					Setting.of(VisualOptions.OLD_ARMOR_DAMAGE, "Armadura roja al recibir daño")),
			Feature.key("zoom", "Zoom", "Mantén la tecla para acercar; la rueda ajusta el zoom.", visual, Zoom::keyName)
				.withSettings(
					Setting.of(VisualOptions.ZOOM_FACTOR, "Aumento", "x"),
					Setting.of(VisualOptions.ZOOM_SMOOTH, "Animación suave"),
					Setting.of(VisualOptions.ZOOM_SCROLL, "Rueda ajusta el zoom"),
					Setting.of(VisualOptions.ZOOM_SENSITIVITY, "Menos sensibilidad con zoom"),
					Setting.of(VisualOptions.ZOOM_CINEMATIC, "Cámara cinematográfica"))
				.withKeys(new FeatureKey("Zoom", Zoom::binding)),
			Feature.toggle("freelook", "Freelook",
				"Mira a tu alrededor en 3ª persona sin girar al personaje.", visual,
				VisualOptions.FREELOOK)
				.markedAsAdvantage()
				.withSettings(
					Setting.of(VisualOptions.FREELOOK_MODE, "Modo", FreelookMode::label),
					Setting.of(VisualOptions.FREELOOK_INVERT_PITCH, "Invertir eje vertical"))
				.withKeys(new FeatureKey("Freelook", Freelook::binding)),
			Feature.toggle("grade", "Color y tono",
				"Brillo, contraste, saturación, temperatura y más sobre toda la imagen.", visual, VisualOptions.GRADE)
				.withSettings(
					Setting.of(VisualOptions.GRADE_BRIGHTNESS, "Brillo", "%"),
					Setting.of(VisualOptions.GRADE_CONTRAST, "Contraste", "%"),
					Setting.of(VisualOptions.GRADE_GAMMA, "Gamma", "%"),
					Setting.of(VisualOptions.GRADE_SATURATION, "Saturación", "%"),
					Setting.of(VisualOptions.GRADE_VIBRANCE, "Vibración", "%"),
					Setting.of(VisualOptions.GRADE_TEMPERATURE, "Temperatura (frío a cálido)", "%"),
					Setting.of(VisualOptions.GRADE_TINT, "Matiz (verde a magenta)", "%")),
			Feature.toggle("motionBlur", "Motion blur", "Estela al mover la cámara; igual a cualquier FPS.", visual,
				VisualOptions.MOTION_BLUR)
				.withSettings(Setting.of(VisualOptions.MOTION_BLUR_STRENGTH, "Intensidad", "%")),
			Feature.toggle("fxaa", "Antialiasing FXAA", "Suaviza los bordes dentados del mundo con un coste mínimo.",
				visual, VisualOptions.FXAA),
			Feature.toggle("sharpen", "Nitidez (CAS)", "Recupera el detalle de las texturas sin halos en los bordes.",
				visual, VisualOptions.SHARPEN)
				.withSettings(Setting.of(VisualOptions.SHARPEN_STRENGTH, "Intensidad", "%")),
			Feature.toggle("bloom", "Bloom suave", "Brillo suave alrededor de las zonas más claras.", visual,
				VisualOptions.BLOOM)
				.withSettings(
					Setting.of(VisualOptions.BLOOM_INTENSITY, "Intensidad", "%"),
					Setting.of(VisualOptions.BLOOM_THRESHOLD, "Umbral de brillo", "%")),
			Feature.toggle("effectsWithPack", "Efectos propios con shader packs",
				"Deja tus efectos de pantalla sobre un shader pack. Apagado, el pack decide la imagen y ganas FPS.", visual,
				VisualOptions.EFFECTS_WITH_PACK),
			Feature.toggle("shadowReuse", "Reutilizar sombras del shader",
				"Dibuja las sombras del pack cada pocos fotogramas, no en todos: más FPS, y las sombras en movimiento van algo atrasadas.",
				visual, VisualOptions.SHADOW_REUSE)
				.withSettings(Setting.of(VisualOptions.SHADOW_REUSE_FRAMES, "Fotogramas entre dibujados", "fotogramas")),
			Feature.toggle("anisotropy", "Filtrado anisotrópico",
				"Suelo nítido a distancia. Necesita mipmaps (Ajustes de vídeo).", visual, VisualOptions.ANISOTROPY)
				.withSettings(Setting.of(VisualOptions.ANISOTROPY_LEVEL, "Nivel", AnisotropyLevel::label)),
			Feature.toggle("legibleLabels", "Texto legible a distancia",
				"Nametags y hologramas crecen un poco con la distancia y su fuente se suaviza.", visual,
				VisualOptions.LEGIBLE_LABELS)
				.withSettings(
					Setting.of(VisualOptions.LABEL_START, "Crecer desde", "bloques"),
					Setting.of(VisualOptions.LABEL_MAX, "Aumento máximo", "%"),
					Setting.of(VisualOptions.FONT_SMOOTH, "Suavizar la fuente")),
			Feature.toggle("ssao", "Oclusión ambiental (SSAO)",
				"Sombras suaves en esquinas y rincones. Cuesta FPS; la mano no se oscurece.", visual, VisualOptions.SSAO)
				.withSettings(
					Setting.of(VisualOptions.SSAO_INTENSITY, "Intensidad", "%"),
					Setting.of(VisualOptions.SSAO_RADIUS, "Alcance (décimas de bloque)", ""),
					Setting.of(VisualOptions.SSAO_SAMPLES, "Calidad (muestras)", "")),
			Feature.toggle("dof", "Profundidad de campo",
				"Desenfoca lo que está lejos o cerca del foco. Cuesta FPS y estorba en PvP.", visual, VisualOptions.DOF)
				.withSettings(
					Setting.of(VisualOptions.DOF_FOCUS, "Enfoque", FocusMode::label),
					Setting.of(VisualOptions.DOF_DISTANCE, "Distancia fija", "bloques"),
					Setting.of(VisualOptions.DOF_STRENGTH, "Intensidad", "%"),
					Setting.of(VisualOptions.DOF_RADIUS, "Desenfoque máximo", "px"),
					Setting.of(VisualOptions.DOF_SPEED, "Velocidad del enfoque", "%"),
					Setting.of(VisualOptions.DOF_SAMPLES, "Calidad (muestras)", "")),
			Feature.toggle("fog", "Niebla propia",
				"Distancia de la niebla del mundo. Agua, lava y ceguera no cambian, salvo con 'Sin niebla'.", visual,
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
					Setting.of(VisualOptions.HURT_SHAKE, "Sacudida al recibir daño", "%"),
					Setting.of(VisualOptions.HIDE_VIGNETTE, "Sin viñeta"),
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
			ClientConfig.get(VisualOptions.OLD_ANIMATIONS), ClientConfig.get(VisualOptions.MOTION_BLUR),
			ClientConfig.get(VisualOptions.FXAA), ClientConfig.get(VisualOptions.SHARPEN),
			ClientConfig.get(VisualOptions.BLOOM), ClientConfig.get(VisualOptions.ANISOTROPY));
	}
}
