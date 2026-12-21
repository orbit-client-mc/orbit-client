package me.hazch.pvpclient.auth;

import me.hazch.pvpclient.core.lang.LangText;

/** The texts of the account button and the account screen; keys under {@code text.auth}. */
public final class AuthTexts {

	// Title screen
	public static final LangText ACCOUNT_BUTTON = LangText.of("text.auth.title.account", "Cuenta: {0}");

	// Account screen
	public static final LangText TITLE = LangText.of("text.auth.screen.title", "Cuenta");
	public static final LangText PLAYING_AS = LangText.of("text.auth.screen.playingAs", "Jugando como: {0}");
	public static final LangText CONFIRM_IN_BROWSER = LangText.of("text.auth.screen.confirmInBrowser",
		"Confirma en el navegador o entra en {0}");
	public static final LangText CODE = LangText.of("text.auth.screen.code", "Código: {0}");
	public static final LangText LAUNCH_ACCOUNT = LangText.of("text.auth.screen.launchAccount",
		"Cuenta con la que se abrió el juego");

	// Account states
	public static final LangText NOT_CONFIGURED = LangText.of("text.auth.state.notConfigured",
		"Login de Microsoft no configurado (falta el client ID)");
	public static final LangText OFFLINE = LangText.of("text.auth.state.offline",
		"Cuenta offline: no puedes entrar a servidores premium");
	public static final LangText CONNECTING = LangText.of("text.auth.state.connecting", "Conectando con Microsoft...");
	public static final LangText LOGGED_IN = LangText.of("text.auth.state.loggedIn",
		"Sesión de Microsoft activa: {0}");

	// Buttons
	public static final LangText LOGIN = LangText.of("text.auth.button.login", "Iniciar sesión con Microsoft");
	public static final LangText SWITCH_ACCOUNT = LangText.of("text.auth.button.switchAccount", "Cambiar de cuenta");
	public static final LangText OPEN_BROWSER = LangText.of("text.auth.button.openBrowser", "Abrir navegador");
	public static final LangText COPY_CODE = LangText.of("text.auth.button.copyCode", "Copiar código");
	public static final LangText LOGOUT = LangText.of("text.auth.button.logout", "Cerrar sesión");
	public static final LangText DONE = LangText.of("text.auth.button.done", "Hecho");

	private AuthTexts() {
	}
}
