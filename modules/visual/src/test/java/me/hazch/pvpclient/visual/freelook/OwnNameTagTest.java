package me.hazch.pvpclient.visual.freelook;

import static org.assertj.core.api.Assertions.assertThat;

import net.minecraft.scoreboard.team.AbstractTeam.Visibility;
import org.junit.jupiter.api.Test;

class OwnNameTagTest {

	@Test
	void showsItWhenYouAreInNoTeam() {
		assertThat(OwnNameTag.isSeenByTeammates(null)).isTrue();
	}

	@Test
	void showsItWhenTheServerLetsYourTeamSeeIt() {
		assertThat(OwnNameTag.isSeenByTeammates(Visibility.ALWAYS)).isTrue();
		assertThat(OwnNameTag.isSeenByTeammates(Visibility.HIDE_FOR_OTHER_TEAMS)).isTrue();
	}

	@Test
	void hidesItWhenTheServerHidesItFromYourTeam() {
		assertThat(OwnNameTag.isSeenByTeammates(Visibility.NEVER)).isFalse();
		assertThat(OwnNameTag.isSeenByTeammates(Visibility.HIDE_FOR_OWN_TEAM)).isFalse();
	}
}
