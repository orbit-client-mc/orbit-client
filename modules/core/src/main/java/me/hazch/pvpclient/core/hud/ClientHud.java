package me.hazch.pvpclient.core.hud;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Every {@link HudElement} of the modules that started, with the player's layout. The HUD reads it each frame and
 * the editor changes it. Before start-up finishes there are no elements and every placement is the default.
 */
public final class ClientHud {

	private static volatile List<ModuleHudElement> elements = List.of();
	private static volatile HudLayoutStore layout;
	private static volatile boolean editing;

	private ClientHud() {
	}

	public static void install(List<ModuleHudElement> installed, HudLayoutStore store) {
		elements = List.copyOf(Objects.requireNonNull(installed, "installed"));
		layout = Objects.requireNonNull(store, "store");
	}

	public static List<ModuleHudElement> elements() {
		return elements;
	}

	public static Optional<ModuleHudElement> find(String key) {
		return elements.stream().filter(element -> element.key().equals(key)).findFirst();
	}

	public static HudPlacement placement(ModuleHudElement element) {
		HudLayoutStore store = layout;
		HudPlacement defaults = element.element().defaultPlacement();
		return store == null ? defaults : store.placement(element.key(), defaults);
	}

	/** Changes the placement in memory; {@link #save} writes it. */
	public static void setPlacement(ModuleHudElement element, HudPlacement placement) {
		HudLayoutStore store = layout;
		if (store != null) {
			store.put(element.key(), placement);
		}
	}

	/** Shows or hides an element and saves at once (used by keys and cards, outside the editor). */
	public static void setVisible(ModuleHudElement element, boolean visible) {
		setPlacement(element, placement(element).withVisible(visible));
		save();
	}

	public static boolean isVisible(String key) {
		return find(key).map(element -> placement(element).visible()).orElse(false);
	}

	/** Every element back to its default placement, in memory. */
	public static void resetAll() {
		HudLayoutStore store = layout;
		if (store != null) {
			store.clear();
		}
	}

	public static void save() {
		HudLayoutStore store = layout;
		if (store != null) {
			store.save();
		}
	}

	/** True while the HUD editor is open: elements show sample content. */
	public static boolean isEditing() {
		return editing;
	}

	public static void setEditing(boolean value) {
		editing = value;
	}
}
