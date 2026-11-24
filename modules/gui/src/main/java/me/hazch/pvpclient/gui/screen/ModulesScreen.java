package me.hazch.pvpclient.gui.screen;

import java.util.List;
import java.util.Map;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.hud.ClientHud;
import me.hazch.pvpclient.core.module.ClientFeatures;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.input.Mouse;

/**
 * The module screen (Right Shift or "Módulos" in the pause menu): one card per {@link Feature} and per HUD element
 * of every module, filtered by category tabs and a search box. Clicking a card switches it (saved at once), its
 * sliders button opens its settings, and "Editar HUD" opens the {@link HudEditorScreen}. Input and state here,
 * drawing in {@link ModulesView}.
 */
public final class ModulesScreen extends Screen {

	private static final int KEY_ESCAPE = 1;
	private static final int KEY_BACKSPACE = 14;
	private static final int KEY_K = 37;
	private static final int MAX_QUERY = 32;
	private static final int LEFT_BUTTON = 0;

	private final Screen parent;
	private final int closeKey;
	private final ModulesView view = new ModulesView();
	private FeatureCategory category;
	private String query = "";
	private boolean searchFocused;
	private float scroll;
	private Card settingsCard;
	private float settingsScroll;

	/**
	 * @param parent   shown again on close (null returns to the game)
	 * @param closeKey key that also closes the screen (the one that opened it), or -1
	 */
	public ModulesScreen(Screen parent, int closeKey) {
		this.parent = parent;
		this.closeKey = closeKey;
	}

	@Override
	public void render(int mouseX, int mouseY, float tickDelta) {
		int pixelX = Mouse.getX();
		int pixelY = minecraft.height - Mouse.getY() - 1;
		view.paint(this, minecraft.width, minecraft.height, pixelX, pixelY, Mouse.isButtonDown(LEFT_BUTTON));
		scroll = Math.max(0.0F, Math.min(scroll, view.maxScroll()));
		settingsScroll = Math.max(0.0F, Math.min(settingsScroll, view.maxSettingsScroll()));
	}

	@Override
	public void handleMouse() {
		int wheel = Mouse.getEventDWheel();
		if (wheel != 0) {
			float step = Integer.signum(wheel) * view.scrollStep();
			if (settingsCard != null) {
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
		settingsCard = null;
	}

	void editHud() {
		editHud(null);
	}

	/** Opens the HUD editor over the game, with {@code selectedKey} (or nothing) selected; it returns here. */
	void editHud(String selectedKey) {
		minecraft.openScreen(new HudEditorScreen(this, selectedKey));
	}
}
