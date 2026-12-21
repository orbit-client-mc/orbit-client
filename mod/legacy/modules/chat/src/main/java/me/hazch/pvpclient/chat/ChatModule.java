package me.hazch.pvpclient.chat;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.Setting;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The chat: timestamps, repeated messages stacked, a longer history, the background's opacity, copying and a sound
 * when someone mentions the player.
 */
public final class ChatModule implements ClientModule {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Chat");

	@Override
	public String id() {
		return "chat";
	}

	@Override
	public List<Option<?>> options() {
		return LegacyChatOptions.ALL;
	}

	@Override
	public List<Feature> features() {
		return List.of(
			Feature.toggle("chat", "Chat mejorado",
				"Hora en cada mensaje, repetidos agrupados, más historial y fondo ajustable.", FeatureCategory.HUD,
				ChatOptions.ENABLED)
				.withSettings(
					Setting.of(ChatOptions.TIMESTAMPS, "Hora"),
					Setting.of(ChatOptions.STACK, "Agrupar mensajes repetidos"),
					Setting.of(ChatOptions.HISTORY, "Historial", "mensajes"),
					Setting.of(LegacyChatOptions.BACKGROUND, "Opacidad del fondo", "%")),
			Feature.toggle("chatCopy", "Copiar mensajes",
				"Con el chat abierto, mantén la tecla elegida y haz clic derecho en un mensaje para copiarlo.",
				FeatureCategory.HUD,
				ChatOptions.COPY)
				.withSettings(Setting.of(ChatOptions.COPY_MODIFIER, "Tecla + clic derecho", CopyModifier::label)),
			Feature.toggle("chatMention", "Aviso de mención",
				"Suena un aviso cuando otro jugador escribe tu nombre en el chat.", FeatureCategory.HUD,
				ChatOptions.MENTION)
				.withSettings(
					Setting.of(ChatOptions.MENTION_SOUND, "Sonido", MentionSound::label),
					Setting.of(ChatOptions.MENTION_VOLUME, "Volumen", "%"),
					Setting.of(ChatOptions.MENTION_PITCH, "Tono", "%")));
	}

	@Override
	public void initialize() {
		MinecraftClientEvents.TICK_END.register(MentionAlert::tick);
		LOGGER.info("Chat module active with {} options", LegacyChatOptions.ALL.size());
	}
}
