package me.hazch.pvpclient.apollo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

class MessageBudgetTest {

	private final AtomicLong clock = new AtomicLong();
	private final MessageBudget budget = new MessageBudget(10, 5, clock::get);

	private int takeAll() {
		int taken = 0;
		while (taken < 1000 && budget.take()) {
			taken++;
		}
		return taken;
	}

	@Test
	void aCostBiggerThanWhatIsLeftIsRefusedAndSpendsNothing() {
		assertThat(budget.take(8)).isTrue();
		assertThat(budget.take(3)).isFalse();
		assertThat(budget.take(2)).isTrue();
		assertThat(budget.take(1)).isFalse();
	}

	@Test
	void allowsABurstThenRefillsAtTheRateWithoutPilingUp() {
		assertThat(takeAll()).isEqualTo(10);

		clock.addAndGet(Duration.ofMillis(400).toNanos());
		assertThat(takeAll()).isEqualTo(2);

		clock.addAndGet(Duration.ofHours(1).toNanos());
		assertThat(takeAll()).isEqualTo(10);
	}
}
