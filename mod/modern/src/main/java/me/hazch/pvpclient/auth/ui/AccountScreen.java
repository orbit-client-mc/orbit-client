package me.hazch.pvpclient.auth.ui;

import java.util.List;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;
import me.hazch.pvpclient.auth.AuthModule;
import me.hazch.pvpclient.auth.AuthTexts;
import me.hazch.pvpclient.auth.LaunchSession;
import me.hazch.pvpclient.auth.account.AccountManager;
import me.hazch.pvpclient.auth.account.AccountManager.State;
import me.hazch.pvpclient.auth.account.GameSessionTarget;
import me.hazch.pvpclient.auth.msa.DeviceCode;
import me.hazch.pvpclient.gui.render.Theme;
import me.hazch.pvpclient.gui.render.UiFont;
import me.hazch.pvpclient.gui.render.UiFonts.Face;
import me.hazch.pvpclient.gui.render.UiRenderer;
import me.hazch.pvpclient.gui.screen.Pointer;
import me.hazch.pvpclient.gui.screen.ScreenWidgets;
import me.hazch.pvpclient.gui.screen.TextWrap;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Log in with a Microsoft account, see who you play as, or go back to the account the game was started with. */
public final class AccountScreen extends Screen {

	private static final int PANEL_WIDTH = 460;
	private static final int PANEL_HEIGHT = 300;
	private static final int SCREEN_MARGIN = 32;
	private static final int PADDING = 24;
	private static final int PANEL_RADIUS = 10;
	private static final int HEADER = 80;
	private static final int FOOTER = 72;
	private static final int BUTTON = 32;
	private static final int GAP = 8;
	private static final int BUTTON_PADDING = 12;
	private static final int BUTTON_TEXT = 13;
	private static final int CODE_BOX = 52;
	private static final int MESSAGE_LINES = 3;
	/** Shadcn green-400 and red-400 on the dark theme, for a session that works and one that failed. */
	private static final int SUCCESS = 0xFF4ADE80;
	private static final int ERROR = 0xFFF87171;

	private final Screen parent;
	private final ScreenWidgets ui = new ScreenWidgets(BUTTON_PADDING, BUTTON_TEXT);
	private State shownState;

	public AccountScreen(Screen parent) {
		super(Component.literal(AuthTexts.TITLE.get()));
		this.parent = parent;
	}

	private static AccountManager accounts() {
		return AuthModule.accounts();
	}

	/** In the game's language when asked (the narrator reads it), not when the screen was made. */
	@Override
	public Component getTitle() {
		return Component.literal(AuthTexts.TITLE.get());
	}

	/** The device-code page opens by itself once, when the code arrives. */
	@Override
	public void tick() {
		State state = accounts().state();
		if (state instanceof State.Waiting waiting && !(shownState instanceof State.Waiting)) {
			openInBrowser(waiting.code());
		}
		shownState = state;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tickDelta) {
		UiRenderer.target(graphics, minecraft.getWindow().getGuiScale());
		int screenWidth = minecraft.getWindow().getWidth();
		int screenHeight = minecraft.getWindow().getHeight();
		ui.begin(screenWidth, screenHeight, Pointer.x(minecraft), Pointer.y(minecraft));
		int width = Math.min(ui.px(PANEL_WIDTH), screenWidth - ui.px(SCREEN_MARGIN));
		int height = Math.min(ui.px(PANEL_HEIGHT), screenHeight - ui.px(SCREEN_MARGIN));
		int x = (screenWidth - width) / 2;
		int y = (screenHeight - height) / 2;
		ui.renderer().roundRect(x, y, width, height, ui.px(PANEL_RADIUS), ui.hairline(), Theme.BORDER, Theme.BACKGROUND);

		State state = accounts().state();
		header(x, y, width);
		int bodyTop = y + ui.px(HEADER);
		if (state instanceof State.Waiting waiting) {
			deviceCode(waiting.code(), x, bodyTop, width);
		} else {
			status(state, x, bodyTop, width);
		}
		footer(state, x, y + height - ui.px(FOOTER), width);
		ui.end();
	}

	private void header(int x, int y, int width) {
		int left = x + ui.px(PADDING);
		ui.font(Face.SEMIBOLD, 18).draw(ui.renderer(), AuthTexts.TITLE.get(), left, y + ui.px(20), Theme.FOREGROUND);
		String playingAs = AuthTexts.PLAYING_AS.format(minecraft.getUser().getName());
		ui.font(Face.REGULAR, 13).draw(ui.renderer(), playingAs, left, y + ui.px(48), Theme.MUTED_FOREGROUND);
		ui.renderer().rect(x, y + ui.px(HEADER) - ui.hairline(), width, ui.hairline(), Theme.BORDER);
	}

	private void deviceCode(DeviceCode code, int x, int top, int width) {
		int left = x + ui.px(PADDING);
		int textWidth = width - 2 * ui.px(PADDING);
		String confirm = AuthTexts.CONFIRM_IN_BROWSER.format(code.verificationUri());
		int y = paragraph(confirm, left, top + ui.px(PADDING), textWidth, Theme.FOREGROUND);
		int boxTop = y + ui.px(GAP * 2);
		ui.renderer().roundRect(left, boxTop, textWidth, ui.px(CODE_BOX), ui.px(PANEL_RADIUS), ui.hairline(), Theme.BORDER,
			Theme.MUTED);
		UiFont mono = ui.font(Face.MONO, 22);
		String userCode = code.userCode();
		mono.drawCentered(ui.renderer(), userCode, left + (textWidth - mono.width(userCode)) / 2.0F, boxTop,
			ui.px(CODE_BOX), Theme.WARNING);
	}

	private void status(State state, int x, int top, int width) {
		boolean isOnLaunchAccount = isOnLaunchAccount(state);
		String text = isOnLaunchAccount ? AuthTexts.LAUNCH_ACCOUNT.get() : describe(state);
		int color = isOnLaunchAccount ? SUCCESS : colorOf(state);
		paragraph(text, x + ui.px(PADDING), top + ui.px(PADDING), width - 2 * ui.px(PADDING), color);
	}

	/** Wrapped text; returns the y below it. */
	private int paragraph(String text, int x, int y, int width, int color) {
		UiFont font = ui.font(Face.REGULAR, 13);
		int lineY = y;
		List<String> lines = TextWrap.wrap(text, width, MESSAGE_LINES, font::width);
		for (String line : lines) {
			font.draw(ui.renderer(), line, x, lineY, color);
			lineY += font.lineHeight();
		}
		return lineY;
	}

	private void footer(State state, int x, int y, int width) {
		ui.renderer().rect(x, y, width, ui.hairline(), Theme.BORDER);
		int height = ui.px(BUTTON);
		int top = y + (ui.px(FOOTER) - height) / 2;
		int left = x + ui.px(PADDING);
		if (state instanceof State.Waiting waiting) {
			left += ui.button(AuthTexts.OPEN_BROWSER.get(), left, top, height, ScreenWidgets.Style.PRIMARY, true,
				() -> openInBrowser(waiting.code())) + ui.px(GAP);
			ui.button(AuthTexts.COPY_CODE.get(), left, top, height, ScreenWidgets.Style.OUTLINE, true,
				() -> minecraft.keyboardHandler.setClipboard(waiting.code().userCode()));
		} else {
			boolean hasAccount = state instanceof State.LoggedIn || isOnLaunchAccount(state);
			String login = hasAccount ? AuthTexts.SWITCH_ACCOUNT.get() : AuthTexts.LOGIN.get();
			boolean canLogIn = !accounts().isBusy() && !(state instanceof State.NotConfigured)
				&& GameSessionTarget.canSwitchNow(minecraft);
			left += ui.button(login, left, top, height, ScreenWidgets.Style.PRIMARY, canLogIn, () -> logIn(state))
				+ ui.px(GAP);
			if (state instanceof State.LoggedIn) {
				ui.button(AuthTexts.LOGOUT.get(), left, top, height, ScreenWidgets.Style.GHOST, true,
					() -> accounts().logout());
			}
		}
		String done = AuthTexts.DONE.get();
		int doneX = x + width - ui.px(PADDING) - ui.buttonWidth(done);
		ui.button(done, doneX, top, height, ScreenWidgets.Style.OUTLINE, true, this::onClose);
	}

	private static void logIn(State state) {
		if (state instanceof State.LoggedIn) {
			accounts().logout();
		}
		accounts().login();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			ui.press(Pointer.eventX(minecraft, event.x()), Pointer.eventY(minecraft, event.y()));
		}
		return true;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	/** Leaving the screen gives up a login still waiting for the browser, so a later approval changes nothing. */
	@Override
	public void removed() {
		accounts().cancelLogin();
	}

	/** No login made here, and the game was started signed in: its session is the one in use. */
	private boolean isOnLaunchAccount(State state) {
		return state instanceof State.Offline && LaunchSession.hasAccount(minecraft.getUser().getAccessToken());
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
			return SUCCESS;
		}
		return state instanceof State.Failed || state instanceof State.NotConfigured ? ERROR : Theme.MUTED_FOREGROUND;
	}

	/** Only the Microsoft link page built from the code, never an address taken from a response. */
	private static void openInBrowser(DeviceCode code) {
		Blaze3D.openUri(code.linkUri());
	}
}
