package me.hazch.pvpclient.gui.screen;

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
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.input.Mouse;

/**
 * The module screen ("Módulos" in the HUD editor): one card per {@link Feature} and per HUD element
 * of every module, filtered by category tabs and a search box. Clicking a card switches it (saved at once), its
 * sliders button opens its settings, the profile button opens the {@link ProfilesPanel}, and "Editar HUD" opens the
 * {@link HudEditorScreen}. Input and state here, drawing in {@link ModulesView}. While a key is being chosen in a
 * card's settings, the next key or mouse button goes to it.
 */
public final class ModulesScreen extends Screen {

	private static final int KEY_ESCAPE = 1;
	private static final int KEY_BACKSPACE = 14;
	private static final int KEY_K = 37;
	private static final int KEY_RETURN = 28;
	private static final int KEY_NUMPAD_ENTER = 156;
	private static final ProfilesPanel.Keys PROFILE_KEYS =
		new ProfilesPanel.Keys(KEY_ESCAPE, KEY_RETURN, KEY_NUMPAD_ENTER, KEY_BACKSPACE);
	private static final int MAX_QUERY = 32;
	private static final int LEFT_BUTTON = 0;

	private final Screen parent;
	private final int closeKey;
	private final ModulesView view = new ModulesView();
	private final TextInput typing = new TextInput();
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

	/**
	 * @param parent   shown again on close (null returns to the game)
	 * @param closeKey key that also closes the screen (the one that opened it), or -1
	 */
	public ModulesScreen(Screen parent, int closeKey) {
		this.parent = parent;
		this.closeKey = closeKey;
	}

	// Typing anywhere searches, so characters are wanted for as long as the screen is open.
	@Override
	public void init() {
		typing.start();
	}

	@Override
	public void removed() {
		typing.stop();
		// An element's size can be changed from its sheet.
		ClientHud.save();
	}

	@Override
	public void render(int mouseX, int mouseY, float tickDelta) {
		int pixelX = Mouse.getX();
		int pixelY = minecraft.height - Mouse.getY() - 1;
		view.paint(this, minecraft.width, minecraft.height, pixelX, pixelY, Mouse.isButtonDown(LEFT_BUTTON));
		scroll = Math.max(0.0F, Math.min(scroll, view.maxScroll()));
		settingsScroll = Math.max(0.0F, Math.min(settingsScroll, view.maxSettingsScroll()));
		profilesScroll = Math.max(0.0F, Math.min(profilesScroll, view.maxProfilesScroll()));
	}

	@Override
	public void handleMouse() {
		if (view.isCapturingKey() && Mouse.getEventButtonState() && view.captureButton(Mouse.getEventButton())) {
			return;
		}
		int wheel = Mouse.getEventDWheel();
		if (wheel != 0) {
			float step = Integer.signum(wheel) * view.scrollStep();
			if (fonts != null) {
				fonts.turnPage(-Integer.signum(wheel));
			} else if (profiles != null) {
				profilesScroll = Math.max(0.0F, Math.min(profilesScroll - step, view.maxProfilesScroll()));
			} else if (settingsCard != null) {
				settingsScroll = Math.max(0.0F, Math.min(settingsScroll - step, view.maxSettingsScroll()));
			} else {
				scroll = Math.max(0.0F, Math.min(scroll - step, view.maxScroll()));
			}
		}
		if (Mouse.getEventButtonState() && Mouse.getEventButton() == LEFT_BUTTON) {
			int x = Mouse.getEventX();
			int y = minecraft.height - Mouse.getEventY() - 1;
			searchFocused = false;
			view.press(x, y);
		}
	}

	@Override
	protected void keyPressed(char chr, int key) {
		// Before anything else: Escape and the key that closes the screen are answers while choosing a key.
		if (view.captureKey(chr, key)) {
			return;
		}
		if (fonts != null) {
			keyPressedInFonts(chr, key);
			return;
		}
		if (profiles != null) {
			if (!profiles.keyPressed(chr, key, closeKey)) {
				closeProfiles();
			}
			return;
		}
		if (settingsCard != null) {
			if (key == KEY_ESCAPE || key == closeKey) {
				closeSettings();
			}
			return;
		}
		if (key == KEY_ESCAPE) {
			if (!query.isEmpty()) {
				setQuery("");
			} else {
				close();
			}
			return;
		}
		if (key == KEY_K && isControlDown()) {
			searchFocused = true;
			return;
		}
		if (key == KEY_BACKSPACE) {
			if (!query.isEmpty()) {
				setQuery(query.substring(0, query.length() - 1));
			}
			return;
		}
		if (isTypeable(chr) && (searchFocused || chr != ' ')) {
			searchFocused = true;
			if (query.length() < MAX_QUERY) {
				setQuery(query + chr);
			}
			return;
		}
		if (key == closeKey && !searchFocused) {
			close();
		}
	}

	/** The search of the font browser takes every character; Escape, or the key that opened the screen, closes it. */
	private void keyPressedInFonts(char chr, int key) {
		if (key == KEY_ESCAPE || key == closeKey && !isTypeable(chr)) {
			closeFonts();
		} else if (key == KEY_BACKSPACE) {
			fonts.eraseLast();
		} else if (isTypeable(chr)) {
			fonts.type(chr);
		}
	}

	@Override
	public boolean shouldPauseGame() {
		return false;
	}

	void close() {
		minecraft.openScreen(parent);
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
			minecraft.openScreen(editor);
		} else {
			minecraft.openScreen(new HudEditorScreen(this, selectedKey, closeKey));
		}
	}
}
