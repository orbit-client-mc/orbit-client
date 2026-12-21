package me.hazch.pvpclient.waypoints;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The waypoints of one server or world, split into named profiles the player switches between (a lobby and a map
 * behind a proxy share an address). Immutable: every change returns a new book, and a change that is not allowed
 * returns the same one.
 */
public record WaypointBook(String active, Map<String, List<Waypoint>> profiles) {

	public static final String DEFAULT_PROFILE = "Principal";
	public static final int MAX_PROFILE_NAME = 20;
	public static final int MAX_PROFILES = 16;
	public static final int MAX_WAYPOINTS = 100;
	/** Colours given to new waypoints in turn; all readable over any scene. */
	public static final List<Integer> PALETTE =
		List.of(0xF87171, 0xFB923C, 0xFACC15, 0x4ADE80, 0x22D3EE, 0x60A5FA, 0xC084FC, 0xF472B6);
	private static final String DEFAULT_NAME = "Waypoint ";

	public WaypointBook {
		Map<String, List<Waypoint>> copy = new LinkedHashMap<>();
		profiles.forEach((name, waypoints) -> copy.put(name, List.copyOf(waypoints)));
		if (!copy.containsKey(Objects.requireNonNull(active, "active"))) {
			throw new IllegalArgumentException("The active profile does not exist: " + active);
		}
		profiles = Collections.unmodifiableMap(copy);
	}

	/** Always the same instance, so a world with no waypoints can be told apart from a change cheaply. */
	public static WaypointBook empty() {
		return Empty.BOOK;
	}

	private static final class Empty {
		private static final WaypointBook BOOK = new WaypointBook(DEFAULT_PROFILE, Map.of(DEFAULT_PROFILE, List.of()));
	}

	/** Nothing the player did would be lost by not saving it. */
	public boolean isPristine() {
		return equals(empty());
	}

	public List<String> profileNames() {
		return List.copyOf(profiles.keySet());
	}

	/** Those of the active profile. */
	public List<Waypoint> waypoints() {
		return profiles.get(active);
	}

	public boolean canAdd() {
		return waypoints().size() < MAX_WAYPOINTS;
	}

	public WaypointBook add(Waypoint waypoint) {
		if (!canAdd()) {
			return this;
		}
		List<Waypoint> next = new ArrayList<>(waypoints());
		next.add(waypoint);
		return withActiveWaypoints(next);
	}

	public WaypointBook replace(int index, Waypoint waypoint) {
		if (index < 0 || index >= waypoints().size()) {
			return this;
		}
		List<Waypoint> next = new ArrayList<>(waypoints());
		next.set(index, waypoint);
		return withActiveWaypoints(next);
	}

	public WaypointBook remove(int index) {
		if (index < 0 || index >= waypoints().size()) {
			return this;
		}
		List<Waypoint> next = new ArrayList<>(waypoints());
		next.remove(index);
		return withActiveWaypoints(next);
	}

	public WaypointBook select(String profile) {
		return profiles.containsKey(profile) && !profile.equals(active) ? new WaypointBook(profile, profiles) : this;
	}

	/** The profile {@code step} places after the active one, going round. */
	public WaypointBook cycle(int step) {
		List<String> names = profileNames();
		return select(names.get(Math.floorMod(names.indexOf(active) + step, names.size())));
	}

	/** Adds an empty profile and switches to it. */
	public WaypointBook createProfile(String rawName) {
		String name = WaypointText.clean(rawName, MAX_PROFILE_NAME);
		if (name.isEmpty() || profiles.size() >= MAX_PROFILES || isTaken(name, null)) {
			return this;
		}
		Map<String, List<Waypoint>> next = new LinkedHashMap<>(profiles);
		next.put(name, List.of());
		return new WaypointBook(name, next);
	}

	public WaypointBook renameActive(String rawName) {
		String name = WaypointText.clean(rawName, MAX_PROFILE_NAME);
		if (name.isEmpty() || name.equals(active) || isTaken(name, active)) {
			return this;
		}
		Map<String, List<Waypoint>> next = new LinkedHashMap<>();
		profiles.forEach((profile, waypoints) -> next.put(profile.equals(active) ? name : profile, waypoints));
		return new WaypointBook(name, next);
	}

	/** Removes the active profile with its waypoints; there is always at least one left. */
	public WaypointBook deleteActive() {
		if (profiles.size() == 1) {
			return this;
		}
		List<String> names = profileNames();
		int index = names.indexOf(active);
		Map<String, List<Waypoint>> next = new LinkedHashMap<>(profiles);
		next.remove(active);
		return new WaypointBook(index > 0 ? names.get(index - 1) : names.get(1), next);
	}

	public String nextName() {
		int number = 1;
		while (hasWaypointNamed(DEFAULT_NAME + number)) {
			number++;
		}
		return DEFAULT_NAME + number;
	}

	public int nextColor() {
		return PALETTE.get(waypoints().size() % PALETTE.size());
	}

	/** The palette colour after {@code rgb}; the first one for a colour that is not in the palette. */
	public static int colorAfter(int rgb) {
		return PALETTE.get((PALETTE.indexOf(rgb) + 1) % PALETTE.size());
	}

	private boolean hasWaypointNamed(String name) {
		return waypoints().stream().anyMatch(waypoint -> waypoint.name().equals(name));
	}

	private boolean isTaken(String name, String except) {
		return profiles.keySet().stream().anyMatch(other -> !other.equals(except) && other.equalsIgnoreCase(name));
	}

	private WaypointBook withActiveWaypoints(List<Waypoint> waypoints) {
		Map<String, List<Waypoint>> next = new LinkedHashMap<>(profiles);
		next.put(active, waypoints);
		return new WaypointBook(active, next);
	}
}
