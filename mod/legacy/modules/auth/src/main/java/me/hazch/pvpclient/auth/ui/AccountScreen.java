package me.hazch.pvpclient.auth.ui;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;

import me.hazch.pvpclient.auth.AuthModule;
import me.hazch.pvpclient.auth.AuthTexts;
import me.hazch.pvpclient.auth.LaunchSession;
import me.hazch.pvpclient.auth.account.AccountManager;
import me.hazch.pvpclient.auth.account.AccountManager.State;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Log in with a Microsoft account, see who you play as, or go back to how the game started. */
public final class AccountScreen extends Screen {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Auth");

	private static final int LOGIN = 0;
	private static final int OPEN_BROWSER = 1;
	private static final int COPY_CODE = 2;
	private static final int LOGOUT = 3;
	private static final int DONE = 4;

	private static final int WHITE = 0xFFFFFF;
	private static final int GREY = 0xA0A0A0;
	private static final int GREEN = 0x55FF55;
	private static final int RED = 0xFF5555;
	private static final int YELLOW = 0xFFFF55;
	private static final int BUTTON_WIDTH = 200;
	private static final int ROW = 24;

	private final Screen parent;
	private ButtonWidget login;
	private ButtonWidget openBrowser;
	private ButtonWidget copyCode;
	private ButtonWidget logout;
	private ButtonWidget done;
	private State shownState;

	public AccountScreen(Screen parent) {
		this.parent = parent;
	}

	private static AccountManager accounts() {
		return AuthModule.accounts();
	}

	@Override
	public void init() {
		int x = width / 2 - BUTTON_WIDTH / 2;
		int y = height / 2;
		buttons.clear();
		// The texts are set by updateButtons, every tick, so they follow the game's language.
		buttons.add(login = new ButtonWidget(LOGIN, x, y, BUTTON_WIDTH, 20, ""));
		buttons.add(openBrowser = new ButtonWidget(OPEN_BROWSER, x, y, BUTTON_WIDTH / 2 - 2, 20, ""));
		buttons.add(copyCode = new ButtonWidget(COPY_CODE, x + BUTTON_WIDTH / 2 + 2, y, BUTTON_WIDTH / 2 - 2, 20, ""));
		buttons.add(logout = new ButtonWidget(LOGOUT, x, y + ROW, BUTTON_WIDTH, 20, ""));
		buttons.add(done = new ButtonWidget(DONE, x, y + ROW * 3, BUTTON_WIDTH, 20, ""));
		shownState = null;
		updateButtons();
	}

	@Override
	public void tick() {
		updateButtons();
	}

	/** Leaving the screen gives up a login still waiting for the browser, so a later approval changes nothing. */
	@Override
	public void removed() {
		accounts().cancelLogin();
	}

	private void updateButtons() {
		State state = accounts().state();
		boolean waiting = state instanceof State.Waiting;
		login.visible = !waiting;
		login.active = !accounts().isBusy() && !(state instanceof State.NotConfigured);
		boolean hasAccount = state instanceof State.LoggedIn || isOnLaunchAccount(state);
		login.message = hasAccount ? AuthTexts.SWITCH_ACCOUNT.get() : AuthTexts.LOGIN.get();
		openBrowser.message = AuthTexts.OPEN_BROWSER.get();
		copyCode.message = AuthTexts.COPY_CODE.get();
		logout.message = AuthTexts.LOGOUT.get();
		done.message = AuthTexts.DONE.get();
		openBrowser.visible = waiting;
		copyCode.visible = waiting;
		logout.visible = state instanceof State.LoggedIn;
		if (waiting && !(shownState instanceof State.Waiting)) {
			openInBrowser(((State.Waiting) state).code().linkUri());
		}
		shownState = state;
	}

	@Override
	protected void buttonClicked(ButtonWidget button) {
		State state = accounts().state();
		switch (button.id) {
			case LOGIN -> {
				if (state instanceof State.LoggedIn) {
					accounts().logout();
				}
				accounts().login();
			}
			case OPEN_BROWSER -> {
				if (state instanceof State.Waiting waiting) {
					openInBrowser(waiting.code().linkUri());
				}
			}
			case COPY_CODE -> {
				if (state instanceof State.Waiting waiting) {
					Screen.setClipboard(waiting.code().userCode());
				}
			}
			case LOGOUT -> accounts().logout();
			case DONE -> minecraft.openScreen(parent);
			default -> {
			}
		}
	}

	@Override
	public void render(int mouseX, int mouseY, float tickDelta) {
		renderBackground();
		int center = width / 2;
		int top = height / 2 - ROW * 3;
		drawCenteredString(textRenderer, AuthTexts.TITLE.get(), center, top - 12, WHITE);
		String playingAs = AuthTexts.PLAYING_AS.format(minecraft.getSession().getUsername());
		drawCenteredString(textRenderer, playingAs, center, top + 4, GREY);

		State state = accounts().state();
		if (state instanceof State.Waiting waiting) {
			String confirm = AuthTexts.CONFIRM_IN_BROWSER.format(waiting.code().verificationUri());
			drawCenteredString(textRenderer, confirm, center, top + 22, WHITE);
			String code = AuthTexts.CODE.format(waiting.code().userCode());
			drawCenteredString(textRenderer, code, center, top + 38, YELLOW);
		} else {
			boolean isOnLaunchAccount = isOnLaunchAccount(state);
			drawCenteredString(textRenderer, isOnLaunchAccount ? AuthTexts.LAUNCH_ACCOUNT.get() : describe(state),
				center, top + 30, isOnLaunchAccount ? GREEN : colorOf(state));
		}
		super.render(mouseX, mouseY, tickDelta);
	}

	/** No login made here, and the game was started signed in: its session is the one in use. */
	private boolean isOnLaunchAccount(State state) {
		return state instanceof State.Offline && LaunchSession.hasAccount(minecraft.getSession().getAccessToken());
	}

	private static String describe(State state) {
		return switch (state) {
			case State.NotConfigured ignored -> AuthTexts.NOT_CONFIGURED.get();
			case State.Offline ignored -> AuthTexts.OFFLINE.get();
			case State.Working ignored -> AuthTexts.CONNECTING.get();
			case State.Waiting ignored -> "";
			case State.LoggedIn loggedIn -> AuthTexts.LOGGED_IN.format(loggedIn.username());
			case State.Failed failed -> failed.message();
		};
	}

	private static int colorOf(State state) {
		if (state instanceof State.LoggedIn) {
			return GREEN;
		}
		return state instanceof State.Failed || state instanceof State.NotConfigured ? RED : GREY;
	}

	/** On a separate thread: {@code Desktop.browse} can block and must not freeze the game. */
	private static void openInBrowser(URI uri) {
		Thread thread = new Thread(() -> {
			try {
				if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
					Desktop.getDesktop().browse(uri);
				}
			} catch (IOException | UnsupportedOperationException | SecurityException e) {
				LOGGER.warn("Could not open the browser; use the code shown on screen", e);
			}
		}, "PvPClient Browser");
		thread.setDaemon(true);
		thread.start();
	}
}
