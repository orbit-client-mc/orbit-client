package me.hazch.pvpclient.core.hud;

import java.util.Objects;

import me.hazch.pvpclient.core.lang.ClientLang;

/**
 * A {@link HudElement} with the id of the module that declared it. A value class rather than a record only so that the keys,
 * looked up for every element on every frame, are built once.
 */
public final class ModuleHudElement {

	private final String moduleId;
	private final HudElement element;
	private final String key;
	private final String nameKey;
	private final String descriptionKey;

	public ModuleHudElement(String moduleId, HudElement element) {
		this.moduleId = Objects.requireNonNull(moduleId, "moduleId");
		this.element = Objects.requireNonNull(element, "element");
		this.key = moduleId + "." + element.id();
		this.nameKey = "hud." + key + ".name";
		this.descriptionKey = "hud." + key + ".description";
	}

	public String moduleId() {
		return moduleId;
	}

	public HudElement element() {
		return element;
	}

	/** Unique across the client, for example {@code "hud.fps"}; the layout file is keyed by it. */
	public String key() {
		return key;
	}

	/** Where language files keep its name: {@code hud.<key>.name}. */
	public String nameKey() {
		return nameKey;
	}

	/** Where language files keep its description: {@code hud.<key>.description}. */
	public String descriptionKey() {
		return descriptionKey;
	}

	/** The name in the game's language, or as the module wrote it. */
	public String name() {
		return ClientLang.text(nameKey, element.name());
	}

	/** The description in the game's language, or as the module wrote it. */
	public String description() {
		return ClientLang.text(descriptionKey, element.description());
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof ModuleHudElement that && moduleId.equals(that.moduleId) && element.equals(that.element);
	}

	@Override
	public int hashCode() {
		return Objects.hash(moduleId, element);
	}

	@Override
	public String toString() {
		return "ModuleHudElement[moduleId=" + moduleId + ", element=" + element + "]";
	}
}
