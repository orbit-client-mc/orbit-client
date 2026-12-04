package me.hazch.pvpclient.waypoints;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class WaypointTextTest {

	@Test
	void removesColourCodesControlCharactersAndOuterSpaces() {
		assertThat(WaypointText.clean("  §cKo§lTH\n\t ", 32)).isEqualTo("KoTH");
		assertThat(WaypointText.clean("base§", 32)).isEqualTo("base");
		assertThat(WaypointText.clean(null, 32)).isEmpty();
	}

	@Test
	void cutsLongTextWithoutSplittingASurrogatePair() {
		assertThat(WaypointText.clean("abcdef", 4)).isEqualTo("abcd");
		assertThat(WaypointText.clean("abc😀", 4)).isEqualTo("abc");
		assertThat(WaypointText.clean("abc  def", 4)).isEqualTo("abc");
	}

	@Test
	void aWaypointOnlyAcceptsCleanNamesAndPositionsInsideTheWorld() {
		assertThatIllegalArgumentException().isThrownBy(() -> new Waypoint(" ", 0, 64, 0, 0, 0xFFFFFF, true));
		assertThatIllegalArgumentException().isThrownBy(() -> new Waypoint("§ca", 0, 64, 0, 0, 0xFFFFFF, true));
		assertThatIllegalArgumentException().isThrownBy(() -> new Waypoint("a", 30_000_001, 64, 0, 0, 0xFFFFFF, true));
		assertThatIllegalArgumentException().isThrownBy(() -> new Waypoint("a", 0, 5000, 0, 0, 0xFFFFFF, true));
		assertThatIllegalArgumentException().isThrownBy(() -> new Waypoint("a", 0, 64, 0, 0, 0x1000000, true));
	}
}
