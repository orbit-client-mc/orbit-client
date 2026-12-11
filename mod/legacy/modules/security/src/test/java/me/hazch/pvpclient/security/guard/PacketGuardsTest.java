package me.hazch.pvpclient.security.guard;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class PacketGuardsTest {

	@Test
	void particleCountIsCappedButSmallCountsPass() {
		assertThat(ParticleLimits.clampCount(0)).isZero();
		assertThat(ParticleLimits.clampCount(50)).isEqualTo(50);
		assertThat(ParticleLimits.clampCount(Integer.MAX_VALUE)).isEqualTo(ParticleLimits.MAX_COUNT);
	}

	@Test
	void explosionWithNonFiniteValuesIsRejected() {
		assertThat(ExplosionGuard.isSane(0, 64, 0, 4f, 0.1f, 0.2f, 0.1f, 20)).isTrue();
		assertThat(ExplosionGuard.isSane(Double.NaN, 64, 0, 4f, 0, 0, 0, 0)).isFalse();
		assertThat(ExplosionGuard.isSane(0, 64, 0, Float.POSITIVE_INFINITY, 0, 0, 0, 0)).isFalse();
		assertThat(ExplosionGuard.isSane(0, 64, 0, 4f, Float.NaN, 0, 0, 0)).isFalse();
		assertThat(ExplosionGuard.isSane(4.0E7, 64, 0, 4f, 0, 0, 0, 0)).isFalse();
		assertThat(ExplosionGuard.isSane(0, 64, 0, 4f, 0, 0, 0, ExplosionGuard.MAX_AFFECTED_BLOCKS + 1)).isFalse();
	}

	@Test
	void explosionKnockbackIsClamped() {
		assertThat(ExplosionGuard.clampVelocity(0.5f)).isEqualTo(0.5f);
		assertThat(ExplosionGuard.clampVelocity(1.0E9f)).isEqualTo(ExplosionGuard.MAX_VELOCITY);
		assertThat(ExplosionGuard.clampVelocity(-1.0E9f)).isEqualTo(-ExplosionGuard.MAX_VELOCITY);
	}

	@Test
	void statusEffectMustBeRegistered() {
		Object[] registry = new Object[32];
		registry[1] = "speed";

		assertThat(StatusEffectGuard.isRegistered(1, registry)).isTrue();
		assertThat(StatusEffectGuard.isRegistered(2, registry)).isFalse();
		assertThat(StatusEffectGuard.isRegistered(-1, registry)).isFalse();
		assertThat(StatusEffectGuard.isRegistered(32, registry)).isFalse();
	}

	@Test
	void lengthPrefixMustFitInTheRemainingBytes() {
		assertThat(PacketLimits.fits(10, 3, 30)).isTrue();
		assertThat(PacketLimits.fits(11, 3, 30)).isFalse();
		assertThat(PacketLimits.fits(-1, 3, 30)).isFalse();
		assertThat(PacketLimits.fits(Integer.MAX_VALUE, 3, Integer.MAX_VALUE)).isFalse();
	}

	@Test
	void trackedDataKeepsOnlyEntriesWhoseTypeMatches() {
		record Entry(int id, int type) {
		}
		Map<Integer, Integer> registered = Map.of(0, 0, 1, 2);
		List<Entry> incoming = List.of(new Entry(0, 0), new Entry(1, 4), new Entry(7, 0));

		List<Entry> kept = SyncedDataFilter.keepMatchingTypes(incoming, Entry::id, Entry::type, registered::get);

		assertThat(kept).containsExactly(new Entry(0, 0));
	}

	@Test
	void trackedDataReturnsSameListWhenEverythingMatches() {
		record Entry(int id, int type) {
		}
		List<Entry> incoming = List.of(new Entry(0, 0));

		List<Entry> kept = SyncedDataFilter.keepMatchingTypes(incoming, Entry::id, Entry::type, id -> 0);

		assertThat(kept).isSameAs(incoming);
	}
}
