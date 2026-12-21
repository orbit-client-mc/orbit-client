package me.hazch.pvpclient.chat;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.Setting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/**
 * The chat: timestamps, repeated messages stacked, a longer history, copying and a sound when someone mentions the
 * player. The background's opacity is left to the game's own Chat Settings.
 */
public final class ChatModule implements ClientModule {

	@Override
	public String id() {
		return "chat";
	}

	@Override
	public List<Option<?>> options() {
		return ChatOptions.ALL;
	}

	@Override
	public List<Feature> features() {
		return List.of(
			Feature.toggle("chat", "Chat mejorado", "Hora en cada mensaje, repetidos agrupados y más historial.",
				FeatureCategory.HUD, ChatOptions.ENABLED)
				.withSettings(
					Setting.of(ChatOptions.TIMESTAMPS, "Hora"),
					Setting.of(ChatOptions.STACK, "Agrupar mensajes repetidos"),
					Setting.of(ChatOptions.HISTORY, "Historial", "mensajes")),
			Feature.toggle("chatCopy", "Copiar mensajes",
				"Con el chat abierto, mantén la tecla elegida y haz clic derecho en un mensaje para copiarlo.",
				FeatureCategory.HUD, ChatOptions.COPY)
				.withSettings(Setting.of(ChatOptions.COPY_MODIFIER, "Tecla + clic derecho", CopyModifier::label)),
			Feature.toggle("chatMention", "Aviso de mención",
				"Suena un aviso cuando otro jugador escribe tu nombre en el chat.", FeatureCategory.HUD,
				ChatOptions.MENTION)
				.withSettings(
					Setting.of(ChatOptions.MENTION_SOUND, "Sonido", MentionSound::label),
					Setting.of(ChatOptions.MENTION_VOLUME, "Volumen", "%"),
					Setting.of(ChatOptions.MENTION_PITCH, "Tono", "%")));
	}

	/** The mixins read the options while the chat works; only the sound preview needs a tick. */
	@Override
	public void initialize() {
		ClientTickEvents.END_CLIENT_TICK.register(MentionAlert::tick);
	}
}
