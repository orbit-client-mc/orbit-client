package me.hazch.pvpclient.core.module;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Initialises every {@link ClientModule} in a deterministic order. A failing module is logged and
 * skipped so it cannot take the rest of the client down with it.
 */
public final class ModuleRegistry {

	public static final String ENTRYPOINT = "pvpclient:module";

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Modules");

	private final List<ClientModule> modules;

	public ModuleRegistry(List<ClientModule> modules) {
		this.modules = Objects.requireNonNull(modules, "modules").stream()
			.sorted(Comparator.comparing(ClientModule::id))
			.toList();
	}

	/** Initialises all modules and returns the ids that started successfully. */
	public List<String> initializeAll() {
		return initializeAll(failure -> LOGGER.error("Module '{}' failed to initialise", failure.module().id(), failure.cause()));
	}

	List<String> initializeAll(Consumer<Failure> onFailure) {
		return modules.stream()
			.filter(module -> tryInitialize(module, onFailure))
			.map(ClientModule::id)
			.toList();
	}

	public List<ClientModule> modules() {
		return modules;
	}

	private static boolean tryInitialize(ClientModule module, Consumer<Failure> onFailure) {
		try {
			module.initialize();
			return true;
		} catch (RuntimeException | LinkageError e) {
			onFailure.accept(new Failure(module, e));
			return false;
		}
	}

	record Failure(ClientModule module, Throwable cause) {
	}
}
