package me.hazch.pvpclient.visual.animation;

import static org.assertj.core.api.Assertions.assertThat;

import me.hazch.pvpclient.visual.animation.OldAnimations.Use;
import net.minecraft.item.UseAction;
import org.junit.jupiter.api.Test;

class OldAnimationsTest {

	@Test
	void eachUseFollowsItsOwnSetting() {
		assertThat(OldAnimations.swingsWhileUsing(Use.BLOCK, true, true, false, false)).isTrue();
		assertThat(OldAnimations.swingsWhileUsing(Use.EAT, true, true, false, false)).isFalse();
		assertThat(OldAnimations.swingsWhileUsing(Use.BOW, true, false, false, true)).isTrue();
	}

	@Test
	void nothingChangesWhenTheFeatureIsOff() {
		for (Use use : Use.values()) {
			assertThat(OldAnimations.swingsWhileUsing(use, false, true, true, true)).isFalse();
		}
	}

	@Test
	void itemsWithoutAUseNeverSwing() {
		assertThat(OldAnimations.swingsWhileUsing(Use.NONE, true, true, true, true)).isFalse();
	}

	@Test
	void drinkingCountsAsEating() {
		assertThat(UseActions.of(UseAction.DRINK)).isEqualTo(Use.EAT);
		assertThat(UseActions.of(UseAction.BLOCK)).isEqualTo(Use.BLOCK);
	}

	@Test
	void aSwingRestartsOnlyAfterHalfOfThePreviousOne() {
		assertThat(OldAnimations.canRestartSwing(false, 0, 6)).isTrue();
		assertThat(OldAnimations.canRestartSwing(true, 1, 6)).isFalse();
		assertThat(OldAnimations.canRestartSwing(true, 3, 6)).isTrue();
		assertThat(OldAnimations.canRestartSwing(true, -1, 6)).isTrue();
	}
}
