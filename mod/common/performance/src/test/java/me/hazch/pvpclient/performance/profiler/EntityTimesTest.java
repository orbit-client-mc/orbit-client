package me.hazch.pvpclient.performance.profiler;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class EntityTimesTest {

	@Test
	void groupsRenderTimeAndCountByEntityType() {
		EntityTimes times = new EntityTimes();
		times.add(String.class, 300);
		times.add(String.class, 100);
		times.add(Integer.class, 50);

		List<EntityTimes.Entry> entries = times.drain(10);

		assertThat(entries).containsExactly(
			new EntityTimes.Entry("String", 400, 2),
			new EntityTimes.Entry("Integer", 50, 1));
	}

	@Test
	void drainStartsANewWindow() {
		EntityTimes times = new EntityTimes();
		times.add(String.class, 300);
		times.drain(10);

		assertThat(times.drain(10)).isEmpty();
	}

	@Test
	void drainKeepsOnlyTheMostExpensiveTypes() {
		EntityTimes times = new EntityTimes();
		times.add(String.class, 1);
		times.add(Integer.class, 5);
		times.add(Long.class, 3);

		assertThat(times.drain(2)).extracting(EntityTimes.Entry::label).containsExactly("Integer", "Long");
	}

	@Test
	void groupsRenderTimeAndCountByLabel() {
		EntityTimes times = new EntityTimes();
		times.add("modelo", 300);
		times.add("modelo", 500);
		times.add("etiqueta", 100);

		List<EntityTimes.Entry> entries = times.drain(10);

		assertThat(entries).containsExactly(
			new EntityTimes.Entry("modelo", 800, 2),
			new EntityTimes.Entry("etiqueta", 100, 1));
	}

	@Test
	void aTypeAndItsSimpleNameAsLabelShareOneRow() {
		EntityTimes times = new EntityTimes();
		times.add(String.class, 300);
		times.add("String", 100);

		assertThat(times.drain(10)).containsExactly(new EntityTimes.Entry("String", 400, 2));
	}
}
