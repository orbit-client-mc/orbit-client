package me.hazch.pvpclient.core.hud;

import java.util.Objects;

/**
 * A {@link HudElement} with the id of the module that declared it. A value class rather than a record only so that the key,
 * looked up for every element on every frame, is built once.
 */
public final class ModuleHudElement {

	private final String moduleId;
	private final HudElement element;
	private final String key;

	public ModuleHudElement(String moduleId, HudElement element) {
		this.moduleId = Objects.requireNonNull(moduleId, "moduleId");
		this.element = Objects.requireNonNull(element, "element");
		this.key = moduleId + "." + element.id();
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
