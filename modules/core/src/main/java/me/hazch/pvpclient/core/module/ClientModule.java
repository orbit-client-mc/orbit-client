package me.hazch.pvpclient.core.module;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudElement;

/**
 * A feature module of the client (security, fixes, perf, ui, third-party add-ons...).
 *
 * <p>Implementations are discovered through the {@value ModuleRegistry#ENTRYPOINT} Fabric entrypoint,
 * so a module only needs to be listed in its own {@code fabric.mod.json}.
 */
public interface ClientModule {

	/** Stable identifier, used for logging and ordering (for example {@code "security"}). */
	String id();

	/** Called once during client start-up, after {@code pvpclient.json} is loaded. */
	void initialize();

	/** Options this module stores in {@code pvpclient.json}; loaded before {@link #initialize()}. */
	default List<Option<?>> options() {
		return List.of();
	}

	/**
	 * Cards this module shows on the module screen (see {@link Feature}); read once, after every module has
	 * initialised. Ids must be unique within the module.
	 */
	default List<Feature> features() {
		return List.of();
	}

	/**
	 * Elements this module draws on the HUD (see {@link HudElement}); read once, after every module has
	 * initialised. Ids must be unique within the module.
	 */
	default List<HudElement> hudElements() {
		return List.of();
	}
}
