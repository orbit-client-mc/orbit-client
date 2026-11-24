package me.hazch.pvpclient.core.hud;

import java.util.Objects;

/** A {@link HudElement} with the id of the module that declared it. */
public record ModuleHudElement(String moduleId, HudElement element) {

	public ModuleHudElement {
		Objects.requireNonNull(moduleId, "moduleId");
		Objects.requireNonNull(element, "element");
	}

	/** Unique across the client, for example {@code "hud.fps"}; the layout file is keyed by it. */
	public String key() {
		return moduleId + "." + element.id();
	}
}
