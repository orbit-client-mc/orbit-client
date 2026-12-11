package me.hazch.pvpclient.waypoints;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class WaypointBookTest {

	private static Waypoint at(String name) {
		return new Waypoint(name, 1, 64, 2, 0, 0xFF0000, true);
	}

	@Test
	void startsWithOneEmptyProfileThatIsNotWorthSaving() {
		WaypointBook book = WaypointBook.empty();

		assertThat(book.active()).isEqualTo("Principal");
		assertThat(book.profileNames()).containsExactly("Principal");
		assertThat(book.waypoints()).isEmpty();
		assertThat(book.isPristine()).isTrue();
	}

	@Test
	void addingReturnsANewBookAndLeavesTheOldOne() {
		WaypointBook before = WaypointBook.empty();

		WaypointBook after = before.add(at("a"));

		assertThat(after.waypoints()).containsExactly(at("a"));
		assertThat(before.waypoints()).isEmpty();
		assertThat(after.isPristine()).isFalse();
	}

	@Test
	void aFullProfileRefusesAnotherWaypoint() {
		WaypointBook book = WaypointBook.empty();
		for (int i = 0; i < WaypointBook.MAX_WAYPOINTS; i++) {
			book = book.add(at("w" + i));
		}

		assertThat(book.canAdd()).isFalse();
		assertThat(book.add(at("more"))).isSameAs(book);
	}

	@Test
	void replacesAndRemovesByPositionAndIgnoresPositionsThatDoNotExist() {
		WaypointBook book = WaypointBook.empty().add(at("a")).add(at("b"));

		assertThat(book.replace(1, at("c")).waypoints()).containsExactly(at("a"), at("c"));
		assertThat(book.remove(0).waypoints()).containsExactly(at("b"));
		assertThat(book.replace(2, at("c"))).isSameAs(book);
		assertThat(book.remove(-1)).isSameAs(book);
	}

	@Test
	void aNewProfileBecomesActiveAndKeepsItsOwnWaypoints() {
		WaypointBook book = WaypointBook.empty().add(at("spawn")).createProfile("  Mapa ").add(at("base"));

		assertThat(book.active()).isEqualTo("Mapa");
		assertThat(book.waypoints()).containsExactly(at("base"));
		assertThat(book.cycle(1).waypoints()).containsExactly(at("spawn"));
		assertThat(book.cycle(-1).active()).isEqualTo("Principal");
		assertThat(book.select("Principal").active()).isEqualTo("Principal");
		assertThat(book.select("nope")).isSameAs(book);
	}

	@Test
	void refusesEmptyRepeatedAndTooManyProfiles() {
		WaypointBook book = WaypointBook.empty();
		assertThat(book.createProfile(" §a ")).isSameAs(book);
		assertThat(book.createProfile("principal")).isSameAs(book);
		for (int i = 1; i < WaypointBook.MAX_PROFILES; i++) {
			book = book.createProfile("p" + i);
		}

		assertThat(book.createProfile("one more")).isSameAs(book);
	}

	@Test
	void renamingKeepsTheOrderAndTheWaypoints() {
		WaypointBook book = WaypointBook.empty().add(at("a")).createProfile("Mapa").select("Principal");

		WaypointBook renamed = book.renameActive("Lobby");

		assertThat(renamed.profileNames()).containsExactly("Lobby", "Mapa");
		assertThat(renamed.active()).isEqualTo("Lobby");
		assertThat(renamed.waypoints()).containsExactly(at("a"));
		assertThat(renamed.renameActive("LOBBY").active()).isEqualTo("LOBBY");
		assertThat(renamed.renameActive("mapa")).isSameAs(renamed);
	}

	@Test
	void deletingActivatesTheProfileBeforeAndTheLastOneStays() {
		WaypointBook book = WaypointBook.empty().createProfile("Mapa").createProfile("Evento");

		WaypointBook less = book.deleteActive();

		assertThat(less.profileNames()).containsExactly("Principal", "Mapa");
		assertThat(less.active()).isEqualTo("Mapa");
		assertThat(WaypointBook.empty().deleteActive().profileNames()).containsExactly("Principal");
	}

	@Test
	void namesAndColoursAdvanceForNewWaypoints() {
		WaypointBook book = WaypointBook.empty().add(at("Waypoint 1")).add(at("Waypoint 3"));

		assertThat(book.nextName()).isEqualTo("Waypoint 2");
		assertThat(book.nextColor()).isEqualTo(WaypointBook.PALETTE.get(2));
		assertThat(WaypointBook.colorAfter(WaypointBook.PALETTE.getLast())).isEqualTo(WaypointBook.PALETTE.getFirst());
		assertThat(WaypointBook.colorAfter(0x123456)).isEqualTo(WaypointBook.PALETTE.getFirst());
	}
}
