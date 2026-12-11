package me.hazch.pvpclient.pvp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import me.hazch.pvpclient.pvp.input.KeyResync;
import me.hazch.pvpclient.pvp.render.HeldItemChange;
import org.junit.jupiter.api.Test;

class PvpRulesTest {

	@Test
	void durabilityLossDoesNotReequipASword() {
		boolean reequip = HeldItemChange.requiresReequip(true, true, true, false);

		assertThat(reequip).isFalse();
	}

	@Test
	void stackSizeOrNbtChangesAreIgnored() {
		// Same item, same slot, same metadata: count/NBT are not inputs at all (bridging, enchant glint).
		assertThat(HeldItemChange.requiresReequip(true, true, false, true)).isFalse();
	}

	@Test
	void differentItemSlotOrVariantReequips() {
		assertThat(HeldItemChange.requiresReequip(false, true, true, true)).isTrue();
		assertThat(HeldItemChange.requiresReequip(true, false, true, true)).isTrue();
		// Non-damageable items use metadata as the variant (wool colour, potion type).
		assertThat(HeldItemChange.requiresReequip(true, true, false, false)).isTrue();
	}

	@Test
	void heldMovementKeysAreRestoredAfterClosingAScreen() {
		record Binding(String name, int keyCode) {
		}
		Binding forward = new Binding("forward", 17);
		Binding sprint = new Binding("sprint", 29);
		Binding jumpOnMouse = new Binding("jump", -96); // mouse button 4
		Binding unbound = new Binding("sneak", 0);
		Set<Integer> keysDown = Set.of(17);
		Set<Integer> buttonsDown = Set.of(4);
		Map<String, Boolean> pressed = new HashMap<>();

		KeyResync.resync(List.of(forward, sprint, jumpOnMouse, unbound), Binding::keyCode, keysDown::contains,
			buttonsDown::contains, (binding, isDown) -> pressed.put(binding.name(), isDown));

		assertThat(pressed).containsExactlyInAnyOrderEntriesOf(Map.of("forward", true, "sprint", false, "jump", true, "sneak", false));
	}
}
