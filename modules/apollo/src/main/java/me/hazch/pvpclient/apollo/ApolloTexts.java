package me.hazch.pvpclient.apollo;

import me.hazch.pvpclient.core.lang.LangText;

/** The texts of Apollo's chat notices and its waypoint screen button; keys under {@code text.apollo}. */
public final class ApolloTexts {

	// Server rules, said in the chat
	public static final LangText NO_HIT_DELAY_REMOVAL = LangText.of("text.apollo.chat.noHitDelayRemoval",
		"El servidor no permite «Quitar retraso de golpe»: queda sin efecto mientras estés aquí.");
	public static final LangText UNENFORCED_RULE = LangText.of("text.apollo.chat.unenforcedRule",
		"El servidor pide «{0}» y este cliente todavía no lo aplica.");

	// Waypoint screen button
	public static final LangText ON_HERE = LangText.of("text.apollo.link.onHere", "Apollo: activado aquí");
	public static final LangText TURN_ON_HERE = LangText.of("text.apollo.link.turnOnHere", "Activar Apollo aquí");
	public static final LangText TURNED_OFF = LangText.of("text.apollo.link.turnedOff",
		"Apollo desactivado en este servidor.");
	public static final LangText TURNED_OFF_NOT_SAVED = LangText.of("text.apollo.link.turnedOffNotSaved",
		"Apollo desactivado, pero no se pudo guardar.");
	public static final LangText NOT_ADDED = LangText.of("text.apollo.link.notAdded",
		"No se pudo añadir el servidor a la lista de Apollo.");
	public static final LangText TURNED_ON = LangText.of("text.apollo.link.turnedOn",
		"Apollo activado: este servidor te verá como Lunar Client.");

	private ApolloTexts() {
	}
}
