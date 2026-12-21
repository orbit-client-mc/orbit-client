package me.hazch.pvpclient.gui.screen;

import com.mojang.blaze3d.platform.InputConstants;
import me.hazch.pvpclient.gui.GuiControls;
import me.hazch.pvpclient.gui.GameGuiTexts;
import me.hazch.pvpclient.gui.render.UiRenderer;
import java.util.List;
import java.util.Map;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.font.FontBrowser;
import me.hazch.pvpclient.core.font.FontCatalogs;
import me.hazch.pvpclient.core.hud.ClientHud;
import me.hazch.pvpclient.core.module.ClientFeatures;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.profile.ClientProfiles;
import me.hazch.pvpclient.core.profile.ProfileStore;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * The module screen ("Módulos" in the HUD editor): one card per {@link Feature} and per HUD element
 * of every module, filtered by category tabs and a search box. Clicking a card switches it (saved at once), its
 * sliders button opens its settings, the profile button opens the {@link ProfilesPanel}, and "Editar HUD" opens the
 * {@link HudEditorScreen}. Input and state here, drawing in {@link ModulesView}. While a key is being chosen in a
 * card's settings, the next key or mouse button goes to it.
 */
public final class ModulesScreen extends Screen {

	private static final int MAX_QUERY = 32;
	private static final ProfilesPanel.Keys PROFILE_KEYS = new ProfilesPanel.Keys(InputConstants.KEY_ESCAPE,
		InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER, InputConstants.KEY_BACKSPACE);
	/** The ISO key next to the left Shift. */
	private static final int NON_US_BACKSLASH_KEY = 100;

	private final Screen parent;
	private final int closeKey;
	private final ModulesView view = new ModulesView();
	private FeatureCategory category;
	private String query = "";
	private boolean searchFocused;
	private float scroll;
	private Card settingsCard;
	private float settingsScroll;
	/** The profiles sheet while it is open, or null. */
	private ProfilesPanel profiles;
	private float profilesScroll;
	/** The font browser over a card's settings while it is open, or null. */
	private FontBrowser fonts;
	private boolean isLeftDown;

	/**
	 * @param parent   shown again on close (null returns to the game)
	 * @param closeKey key that also closes the screen (the one that opened it), or -1
	 */
	public ModulesScreen(Screen parent, int closeKey) {
		super(Component.literal(GameGuiTexts.MODULES_TITLE.get()));
		this.parent = parent;
		this.closeKey = closeKey;
	}

	/** In the game's language when asked (the narrator reads it), not when the screen was made. */
	@Override
	public Component getTitle() {
		return Component.literal(GameGuiTexts.MODULES_TITLE.get());
	}

	/**
	 * Typed characters only arrive while text input is on, and opening a screen turns it off. Search starts by
	 * typing, so it stays on for as long as the screen is open.
	 */
	@Override
	protected void init() {
		minecraft.textInputManager().startTextInput(this);
	}

	@Override
	public void removed() {
		isLeftDown = false;
		// An element's size can be changed from its sheet.
		ClientHud.save();
	}

	/** Nothing behind: the view dims the game itself. */
	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tickDelta) {
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tickDelta) {
		UiRenderer.target(graphics, minecraft.getWindow().getGuiScale());
		view.paint(this, minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight(), Pointer.x(minecraft),
			Pointer.y(minecraft), isLeftDown);
		scroll = Math.max(0.0F, Math.min(scroll, view.maxScroll()));
		settingsScroll = Math.max(0.0F, Math.min(settingsScroll, view.maxSettingsScroll()));
		profilesScroll = Math.max(0.0F, Math.min(profilesScroll, view.maxProfilesScroll()));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			isLeftDown = true;
		}
		if (view.isCapturingKey() && view.captureButton(event.button())) {
			return true;
		}
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			searchFocused = false;
			view.press(Pointer.eventX(minecraft, event.x()), Pointer.eventY(minecraft, event.y()));
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			isLeftDown = false;
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double amountX, double amountY) {
		float step = (float) Math.signum(amountY) * view.scrollStep();
		if (fonts != null) {
			fonts.turnPage(-(int) Math.signum(amountY));
		} else if (profiles != null) {
			profilesScroll = Math.max(0.0F, Math.min(profilesScroll - step, view.maxProfilesScroll()));
		} else if (settingsCard != null) {
			settingsScroll = Math.max(0.0F, Math.min(settingsScroll - step, view.maxSettingsScroll()));
		} else {
			scroll = Math.max(0.0F, Math.min(scroll - step, view.maxScroll()));
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		// Before anything else: Escape and the key that closes the screen are answers while choosing a key.
		if (view.captureKey(key)) {
			return true;
		}
		if (fonts != null) {
			fontsKey(key);
		} else if (profiles != null) {
			if (!profiles.keyPressed((char) 0, key, closeKey)) {
				closeProfiles();
			}
		} else if (settingsCard != null) {
			if (key == InputConstants.KEY_ESCAPE || key == closeKey) {
				closeSettings();
			}
		} else {
			searchKey(event);
		}
		return true;
	}

	/** The font browser's search takes every character; Escape, or the key that opened the screen, closes it. */
	private void fontsKey(int key) {
		if (key == InputConstants.KEY_ESCAPE || key == closeKey && !isPrintableKey(key)) {
			closeFonts();
		} else if (key == InputConstants.KEY_BACKSPACE) {
			fonts.eraseLast();
		}
	}

	private void searchKey(KeyEvent event) {
		int key = event.key();
		if (key == InputConstants.KEY_ESCAPE) {
			if (!query.isEmpty()) {
				setQuery("");
			} else {
				close();
			}
		} else if (key == InputConstants.KEY_K && event.hasControlDown()) {
			searchFocused = true;
		} else if (key == InputConstants.KEY_BACKSPACE) {
			if (!query.isEmpty()) {
				setQuery(query.substring(0, query.length() - 1));
			}
		} else if (key == closeKey && !searchFocused && !isPrintableKey(key)) {
			GuiControls.closedByMenuKey();
			close();
		}
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (view.isCapturingKey() || !Character.isBmpCodePoint(event.codepoint())) {
			return true;
		}
		char chr = (char) event.codepoint();
		if (fonts != null) {
			if (isTypeable(chr)) {
				fonts.type(chr);
			}
		} else if (profiles != null) {
			profiles.keyPressed(chr, 0, closeKey);
		} else if (settingsCard == null && isTypeable(chr) && (searchFocused || chr != ' ')) {
			searchFocused = true;
			if (query.length() < MAX_QUERY) {
				setQuery(query + chr);
			}
		}
		return true;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	static boolean isPrintableKey(int key) {
		// Keys are numbered by position: letters and digits, then space and punctuation after Return, Esc,
		// Backspace and Tab.
		return key >= InputConstants.KEY_A && key <= InputConstants.KEY_0
			|| key >= InputConstants.KEY_SPACE && key <= InputConstants.KEY_SLASH
			|| key == NON_US_BACKSLASH_KEY;
	}

	void close() {
		minecraft.gui.setScreen(parent);
	}

	private void setQuery(String value) {
		query = value;
		scroll = 0.0F;
	}

	private static boolean isTypeable(char chr) {
		return chr >= ' ' && !Character.isISOControl(chr) && chr != '§';
	}

	// State and actions for ModulesView.

	private static List<Card> cards() {
		return Card.of(ClientFeatures.all(), ClientHud.elements());
	}

	List<Card> visible() {
		return FeatureFilter.filter(cards(), category, query);
	}

	Map<FeatureCategory, Integer> counts() {
		return FeatureFilter.counts(cards());
	}

	int total() {
		return ClientFeatures.all().size() + ClientHud.elements().size();
	}

	FeatureCategory category() {
		return category;
	}

	String query() {
		return query;
	}

	boolean searchFocused() {
		return searchFocused;
	}

	float scroll() {
		return scroll;
	}

	void selectCategory(FeatureCategory selected) {
		category = selected;
		scroll = 0.0F;
	}

	void focusSearch() {
		searchFocused = true;
	}

	Card settingsCard() {
		return settingsCard;
	}

	float settingsScroll() {
		return settingsScroll;
	}

	/** Switches a toggle's option, or shows/hides a HUD element; both are saved at once. */
	void toggle(Card card) {
		switch (card) {
			case Card.FeatureCard featureCard -> {
				if (featureCard.entry().feature() instanceof Feature.Toggle toggle) {
					ClientConfig.set(toggle.option(), !ClientConfig.get(toggle.option()));
				}
			}
			case Card.HudCard hudCard -> ClientHud.setVisible(hudCard.element(), !ClientHud.placement(hudCard.element()).visible());
		}
	}

	void openSettings(Card card) {
		settingsCard = card;
		settingsScroll = 0.0F;
	}

	void closeSettings() {
		fonts = null;
		view.cancelCapture();
		settingsCard = null;
		ClientHud.save();
	}

	/** The profiles sheet while it is open, or null. */
	ProfilesPanel profiles() {
		return profiles;
	}

	float profilesScroll() {
		return profilesScroll;
	}

	/** The name of the active profile, or null before the client has them. */
	String activeProfile() {
		return ClientProfiles.get().map(ProfileStore::active).orElse(null);
	}

	void openProfiles() {
		ClientProfiles.get().ifPresent(store -> {
			searchFocused = false;
			profiles = new ProfilesPanel(store, PROFILE_KEYS);
			profilesScroll = 0.0F;
		});
	}

	void closeProfiles() {
		profiles = null;
	}

	/** The font browser sheet while it is open, or null. */
	FontBrowser fonts() {
		return fonts;
	}

	/** Whether the font module is there to browse. */
	boolean canBrowseFonts() {
		return FontCatalogs.get().isPresent();
	}

	void openFonts() {
		FontCatalogs.get().ifPresent(catalog -> {
			catalog.open();
			searchFocused = false;
			fonts = new FontBrowser(catalog);
		});
	}

	void closeFonts() {
		fonts = null;
	}

	void editHud() {
		editHud(null);
	}

	/**
	 * Opens the HUD editor over the game, with {@code selectedKey} (or nothing) selected. When this screen was
	 * opened from the editor it goes back to that one, so the two never pile up on each other.
	 */
	void editHud(String selectedKey) {
		if (parent instanceof HudEditorScreen editor) {
			editor.focus(selectedKey);
			minecraft.gui.setScreen(editor);
		} else {
			minecraft.gui.setScreen(new HudEditorScreen(this, selectedKey, closeKey));
		}
	}
}
