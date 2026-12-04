package me.hazch.pvpclient.waypoints;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.apache.logging.log4j.LogManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WaypointStoreTest {

	private static final String SERVER = "mp:play.example.net";

	@TempDir
	Path dir;

	private Path file() {
		return dir.resolve("pvpclient-waypoints.json");
	}

	private WaypointStore load() {
		return WaypointStore.load(file(), LogManager.getLogger("test"));
	}

	private static WaypointBook oneWaypoint() {
		return WaypointBook.empty().add(new Waypoint("a", 0, 0, 0, 0, 0, true));
	}

	private List<String> filesStartingWith(String prefix) throws IOException {
		try (Stream<Path> files = Files.list(dir)) {
			return files.map(path -> path.getFileName().toString()).filter(name -> name.startsWith(prefix)).toList();
		}
	}

	@Test
	void whatIsSavedIsLoadedBackWithProfilesInOrder() {
		WaypointBook book = WaypointBook.empty()
			.add(new Waypoint("Spawn", -12, 70, 3000, 0, 0x00FF7F, true))
			.createProfile("Mapa")
			.add(new Waypoint("Base", 5, 64, 5, -1, 0xFF5555, false));
		WaypointStore store = load();
		store.put(SERVER, book);

		assertThat(store.save()).isTrue();

		assertThat(load().book(SERVER)).isEqualTo(book);
		assertThat(load().book(SERVER).profileNames()).containsExactly("Principal", "Mapa");
		assertThat(load().book("sp:other")).isEqualTo(WaypointBook.empty());
	}

	@Test
	void aBookWithNothingInItIsNotWritten() throws IOException {
		WaypointStore store = load();
		store.put(SERVER, oneWaypoint());
		store.put(SERVER, WaypointBook.empty());
		store.save();

		assertThat(Files.readString(file())).doesNotContain(SERVER);
	}

	@Test
	void aFileFromANewerClientIsLeftUntouched() throws IOException {
		String newer = "{\"schema\":2,\"contexts\":{}}";
		Files.writeString(file(), newer);
		WaypointStore store = load();
		store.put(SERVER, oneWaypoint());

		assertThat(store.isReadOnly()).isTrue();
		assertThat(store.save()).isFalse();
		assertThat(Files.readString(file())).isEqualTo(newer);
	}

	@Test
	void anOversizedFileIsNeitherReadNorOverwritten() throws IOException {
		Files.writeString(file(), " ".repeat(WaypointStore.MAX_FILE_BYTES + 1));
		WaypointStore store = load();

		assertThat(store.isReadOnly()).isTrue();
		assertThat(store.save()).isFalse();
		assertThat(Files.size(file())).isEqualTo(WaypointStore.MAX_FILE_BYTES + 1L);
	}

	@Test
	void badEntriesAreSkippedAndTheOriginalIsKeptAside() throws IOException {
		String original = """
			{"schema":1,"contexts":{"mp:a":{"active":"gone","profiles":{"P":[
			{"name":"ok","x":1,"y":2,"z":3,"dimension":0,"color":"#ff0000","visible":true},
			{"name":"no position","dimension":0,"color":"#ff0000","visible":true},
			{"name":"fraction","x":1.5,"y":2,"z":3,"dimension":0,"color":"#ff0000","visible":true},
			{"name":"far","x":99999999999,"y":2,"z":3,"dimension":0,"color":"#ff0000","visible":true},
			7]}},"mp:broken":[]}}""";
		Files.writeString(file(), original);

		WaypointBook book = load().book("mp:a");

		assertThat(book.waypoints()).extracting(Waypoint::name).containsExactly("ok");
		assertThat(book.active()).isEqualTo("P");
		List<String> kept = filesStartingWith("pvpclient-waypoints.json.discarded-");
		assertThat(kept).hasSize(1);
		assertThat(Files.readString(dir.resolve(kept.getFirst()))).isEqualTo(original);
	}

	@Test
	void aFileThatIsReadInFullLeavesNoCopy() throws IOException {
		WaypointStore store = load();
		store.put(SERVER, oneWaypoint());
		store.save();

		load();

		assertThat(filesStartingWith("pvpclient-waypoints.json.")).isEmpty();
	}

	@Test
	void aCorruptFileIsMovedAsideAndSavingWorksAgain() throws IOException {
		Files.writeString(file(), "[[[ not json");
		WaypointStore store = load();

		assertThat(store.isReadOnly()).isFalse();
		assertThat(filesStartingWith("pvpclient-waypoints.json.corrupt-")).hasSize(1);
	}

	@Test
	void refusesMoreServersThanTheCapButStillUpdatesKnownOnes() {
		WaypointStore store = load();
		for (int i = 0; i < WaypointStore.MAX_CONTEXTS; i++) {
			assertThat(store.put("mp:" + i, oneWaypoint())).isTrue();
		}

		assertThat(store.put("mp:extra", oneWaypoint())).isFalse();
		assertThat(store.put("mp:0", oneWaypoint().add(new Waypoint("b", 0, 0, 0, 0, 0, true)))).isTrue();
	}
}
