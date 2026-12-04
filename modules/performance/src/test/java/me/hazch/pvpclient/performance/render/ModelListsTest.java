package me.hazch.pvpclient.performance.render;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class ModelListsTest {

	private static final int WHITE = -1;
	private static final int GLINT = -8372020;

	/** Hands out 1, 2, 3... and remembers what was deleted. */
	private static final class FakeLists implements ModelLists.Lists {
		int next = 1;
		final List<Integer> deleted = new ArrayList<>();

		@Override
		public int allocate() {
			return next++;
		}

		@Override
		public void delete(int id) {
			deleted.add(id);
		}
	}

	private final FakeLists lists = new FakeLists();
	private final Object sword = new Object();
	private final Object bow = new Object();
	private final Object potion = new Object();

	/** The potion's quads use tint indices 0 and 1; the others none. */
	private ModelLists<Object> cache(int max) {
		return new ModelLists<>(max, lists, model -> model == potion ? new int[] {0, 1} : new int[0]);
	}

	@Test
	void anUntintedModelIsCompiledOnceAndThenReplayed() {
		ModelLists<Object> cache = cache(8);

		int first = cache.lookup(sword, WHITE);
		int second = cache.lookup(sword, WHITE);

		assertThat(first).isNegative();
		assertThat(second).isEqualTo(-first);
	}

	@Test
	void theGlintGetsItsOwnListBecauseItsVertexColourDiffers() {
		ModelLists<Object> cache = cache(8);

		int white = -cache.lookup(sword, WHITE);
		int glint = -cache.lookup(sword, GLINT);

		assertThat(glint).isPositive().isNotEqualTo(white);
		assertThat(cache.lookup(sword, GLINT)).isEqualTo(glint);
		assertThat(cache.lookup(sword, WHITE)).isEqualTo(white);
	}

	@Test
	void aModelsTintIndicesAreWorkedOutOnceAndKeptAcrossLookups() {
		int[] asked = {0};
		ModelLists<Object> cache = new ModelLists<>(8, lists, model -> {
			asked[0]++;
			return new int[] {0};
		});

		cache.tintIndices(sword);
		cache.lookup(sword, WHITE);
		cache.lookup(sword, GLINT);

		assertThat(cache.tintIndices(sword)).containsExactly(0);
		assertThat(asked[0]).isEqualTo(1);
	}

	@Test
	void aModelWithoutTintedQuadsHasNoTintIndices() {
		ModelLists<Object> cache = new ModelLists<>(8, lists, model -> null);

		assertThat(cache.tintIndices(sword)).isEmpty();
		assertThat(cache(8).tintIndices(potion)).containsExactly(0, 1);
	}

	@Test
	void aTintedModelStillGetsListsForTheColoursTheCallerAsksFor() {
		ModelLists<Object> cache = cache(8);

		int glint = cache.lookup(potion, GLINT);

		assertThat(glint).isNegative();
		assertThat(cache.lookup(potion, GLINT)).isEqualTo(-glint);
	}

	@Test
	void aResetForSpaceKeepsTheModelsTintIndices() {
		ModelLists<Object> cache = cache(1);
		cache.lookup(potion, WHITE);

		cache.lookup(potion, GLINT);

		assertThat(cache.tintIndices(potion)).containsExactly(0, 1);
	}

	@Test
	void modelsAreToldApartByIdentity() {
		ModelLists<Object> cache = cache(8);

		int sword = -cache.lookup(this.sword, WHITE);
		int bow = -cache.lookup(this.bow, WHITE);

		assertThat(bow).isNotEqualTo(sword);
	}

	@Test
	void clearDeletesEveryListAndStartsOver() {
		ModelLists<Object> cache = cache(8);
		int white = -cache.lookup(sword, WHITE);
		int glint = -cache.lookup(sword, GLINT);

		cache.clear();

		assertThat(lists.deleted).containsExactlyInAnyOrder(white, glint);
		assertThat(cache.listCount()).isZero();
		assertThat(cache.lookup(sword, WHITE)).isNegative();
	}

	@Test
	void aFullCacheDeletesEverythingBeforeMakingTheNextList() {
		ModelLists<Object> cache = cache(2);
		int a = -cache.lookup(sword, WHITE);
		int b = -cache.lookup(sword, GLINT);

		int c = cache.lookup(bow, WHITE);

		assertThat(c).isNegative();
		assertThat(lists.deleted).containsExactlyInAnyOrder(a, b);
		assertThat(cache.listCount()).isEqualTo(1);
		assertThat(cache.lookup(sword, WHITE)).as("rebuilt after the reset").isNegative();
	}

	@Test
	void aListThatFailedToCompileIsDeletedAndMadeAgainNextTime() {
		ModelLists<Object> cache = cache(8);
		int failed = -cache.lookup(sword, WHITE);

		cache.forget(sword, WHITE);

		assertThat(lists.deleted).containsExactly(failed);
		assertThat(cache.listCount()).isZero();
		assertThat(cache.lookup(sword, WHITE)).isNegative().isNotEqualTo(-failed);
	}

	@Test
	void forgettingSomethingNeverCachedDoesNothing() {
		ModelLists<Object> cache = cache(8);

		cache.forget(sword, WHITE);
		cache.tintIndices(potion);
		cache.forget(potion, WHITE);

		assertThat(lists.deleted).isEmpty();
	}

	@Test
	void aModelCanHoldMoreColoursThanItsFirstSlots() {
		ModelLists<Object> cache = cache(8);
		int[] ids = new int[4];
		for (int color = 0; color < ids.length; color++) {
			ids[color] = -cache.lookup(sword, color);
		}

		for (int color = 0; color < ids.length; color++) {
			assertThat(cache.lookup(sword, color)).isEqualTo(ids[color]);
		}
	}

	@Test
	void aLimitBelowOneIsRefused() {
		assertThatThrownBy(() -> new ModelLists<>(0, lists, model -> new int[0]))
			.isInstanceOf(IllegalArgumentException.class);
	}
}
