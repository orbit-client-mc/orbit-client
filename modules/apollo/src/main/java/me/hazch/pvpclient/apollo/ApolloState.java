package me.hazch.pvpclient.apollo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import me.hazch.pvpclient.waypoints.ServerWaypoints;

/** What the connected server has told the client. Lives in memory and is forgotten when the connection ends. */
public final class ApolloState {

	private static final String WAYPOINT = "waypoint";
	private static final String COMBAT = "combat";
	private static final String SERVER_RULE = "server_rule";
	private static final String MOD_SETTING = "mod_setting";
	private static final String DISABLE_MISS_PENALTY = "disable-miss-penalty";
	/** Server rules that turn off something the client has and that it cannot yet obey. */
	private static final List<String> UNENFORCED_RULES = List.of("disable-shaders");
	/** The modules and options the client reads. Nothing else is kept: a server could send new names forever. */
	private static final Map<String, Set<String>> READ = Map.of(
		WAYPOINT, Set.of(),
		COMBAT, Set.of(DISABLE_MISS_PENALTY),
		SERVER_RULE, Set.copyOf(UNENFORCED_RULES),
		MOD_SETTING, Set.of());

	private final ServerWaypoints waypoints;
	private final Map<String, ApolloMessage.Module> modules = new HashMap<>();

	public ApolloState(ServerWaypoints waypoints) {
		this.waypoints = waypoints;
	}

	/** @return false when the message was left aside: its module is off, or there is no room */
	public boolean apply(ApolloMessage message) {
		return switch (message) {
			case ApolloMessage.ModuleSettings settings -> {
				configure(settings.modules());
				yield true;
			}
			case ApolloMessage.World world -> {
				waypoints.setWorld(world.name());
				yield true;
			}
			case ApolloMessage.DisplayWaypoint display -> isOn(WAYPOINT) && waypoints.display(display.waypoint());
			case ApolloMessage.RemoveWaypoint remove -> {
				waypoints.remove(remove.name());
				yield true;
			}
			case ApolloMessage.SetWaypointHidden hidden -> {
				waypoints.setHidden(hidden.name(), hidden.hidden());
				yield true;
			}
			case ApolloMessage.ResetWaypoints reset -> {
				waypoints.reset();
				yield true;
			}
		};
	}

	/** With the combat module on, the server has to allow it explicitly: its "no" beats the player's option. */
	public boolean forbidsHitDelayRemoval() {
		return isOn(COMBAT) && !modules.get(COMBAT).flags().getOrDefault(DISABLE_MISS_PENALTY, false);
	}

	/** Restrictions the server set that the client does not obey, to tell the player about them. */
	public List<String> unenforced() {
		List<String> restrictions = new ArrayList<>();
		if (isOn(MOD_SETTING) && modules.get(MOD_SETTING).hasSettings()) {
			restrictions.add(MOD_SETTING);
		}
		if (isOn(SERVER_RULE)) {
			for (String rule : UNENFORCED_RULES) {
				if (modules.get(SERVER_RULE).flags().getOrDefault(rule, false)) {
					restrictions.add(SERVER_RULE + " " + rule);
				}
			}
		}
		return List.copyOf(restrictions);
	}

	/**
	 * The player turned Apollo off without leaving: what the server showed goes away and no more waypoints are
	 * taken, but what it forbade stays forbidden.
	 */
	public void withdraw() {
		modules.remove(WAYPOINT);
		waypoints.clear();
	}

	public void close() {
		modules.clear();
		waypoints.clear();
	}

	/** How many modules and options are being kept. */
	int remembered() {
		return modules.values().stream().mapToInt(module -> 1 + module.flags().size()).sum();
	}

	/** A message only speaks about the modules it lists. */
	private void configure(Map<String, ApolloMessage.Module> changed) {
		changed.forEach((name, module) -> {
			Set<String> read = READ.get(name);
			if (read != null) {
				Map<String, Boolean> flags = new HashMap<>(module.flags());
				flags.keySet().retainAll(read);
				modules.put(name, new ApolloMessage.Module(module.enabled(), flags, module.hasSettings()));
			}
		});
		if (changed.containsKey(WAYPOINT) && !isOn(WAYPOINT)) {
			waypoints.reset();
		}
	}

	private boolean isOn(String module) {
		ApolloMessage.Module settings = modules.get(module);
		return settings != null && settings.enabled();
	}
}
