package me.hazch.pvpclient.visual.bench;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BenchCommandsTest {

	private static final Pattern SUMMON = Pattern.compile("/summon ArmorStand (-?\\d+\\.\\d) (-?\\d+) (-?\\d+\\.\\d) \\{NoGravity:1b,ShowArms:1b}");

	private Locale saved;

	@BeforeEach
	void useASpanishComputer() {
		saved = Locale.getDefault();
		Locale.setDefault(Locale.forLanguageTag("es-ES"));
	}

	@AfterEach
	void restoreTheLocale() {
		Locale.setDefault(saved);
	}

	@Test
	void everyCommandFitsInWhatTheGameSendsOfAChatLine() {
		// The worst coordinates the game allows; a line the game cuts is a command that fails.
		List<String> commands = BenchCommands.setup(-29_999_999, 255, -29_999_999, 200);

		assertThat(commands).isNotEmpty().allSatisfy(command -> assertThat(command.length()).isLessThanOrEqualTo(BenchCommands.MAX_LENGTH));
	}

	@Test
	void everyCommandIsAnActualCommand() {
		assertThat(BenchCommands.setup(10, 64, -20, 5)).allSatisfy(command -> assertThat(command).startsWith("/"));
	}

	@Test
	void numbersUseADotWhateverTheLocaleOfTheComputer() {
		List<String> commands = BenchCommands.setup(10, 64, -20, 5);

		// The only comma a command may have is the one in the data tag of a stand; a decimal comma would not match the pattern.
		assertThat(commands.stream().filter(c -> c.startsWith("/summon"))).hasSize(5).allMatch(SUMMON.asMatchPredicate());
		assertThat(commands.get(commands.size() - 1)).isEqualTo("/tp @p 10.5 94 -19.5 0.0 10.0");
	}

	@Test
	void theWorldIsStillByDayWithClearSkyAndNothingSpawning() {
		List<String> commands = BenchCommands.setup(0, 64, 0, 0);

		assertThat(commands).contains("/gamerule doDaylightCycle false", "/gamerule doWeatherCycle false", "/gamerule doMobSpawning false",
			"/time set 2000", "/weather clear 1000000");
	}

	@Test
	void theStandsOfAnEarlierRunAreRemovedBeforeNewOnesAreMade() {
		List<String> commands = BenchCommands.setup(0, 64, 0, 3);

		int kill = commands.indexOf("/kill @e[type=ArmorStand]");
		int firstSummon = commands.stream().filter(c -> c.startsWith("/summon")).findFirst().map(commands::indexOf).orElse(-1);
		assertThat(kill).isGreaterThanOrEqualTo(0).isLessThan(firstSummon);
	}

	@Test
	void theTeleportComesLast() {
		List<String> commands = BenchCommands.setup(0, 64, 0, 4);

		assertThat(commands.get(commands.size() - 1)).startsWith("/tp @p ");
		assertThat(commands.stream().filter(c -> c.startsWith("/tp")).count()).isEqualTo(1);
	}

	@Test
	void thereAreAsManyStandsAsAsked() {
		assertThat(BenchCommands.setup(0, 64, 0, 0).stream().filter(c -> c.startsWith("/summon"))).isEmpty();
		assertThat(BenchCommands.setup(0, 64, 0, 48).stream().filter(c -> c.startsWith("/summon"))).hasSize(48);
	}

	@Test
	void theStandsAreAtDistinctPlacesInsideTheRing() {
		List<String> commands = BenchCommands.setup(100, 70, -50, 60);
		Set<String> places = new HashSet<>();

		for (String command : commands) {
			Matcher match = SUMMON.matcher(command);
			if (!match.matches()) {
				continue;
			}
			double dx = Double.parseDouble(match.group(1)) - 100.5;
			double dz = Double.parseDouble(match.group(3)) + 49.5;
			double distance = Math.hypot(dx, dz);
			assertThat(distance).isBetween(BenchCommands.STAND_MIN_RADIUS - 0.2, BenchCommands.STAND_MAX_RADIUS + 0.2);
			assertThat(match.group(2)).isEqualTo("70");
			places.add(match.group(1) + "," + match.group(3));
		}
		assertThat(places).hasSize(60);
	}

	@Test
	void theSameWorldGivesTheSameCommandsEveryTime() {
		assertThat(BenchCommands.setup(7, 65, 9, 30)).isEqualTo(BenchCommands.setup(7, 65, 9, 30));
	}
}
