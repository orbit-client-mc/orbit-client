package me.hazch.pvpclient.performance.render;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Which display list holds an item model drawn in one vertex colour, and which tint indices the model's quads use. A model is the
 * same vertices every time it is drawn in the same colour; the caller decides which colour a draw really has (see
 * {@link ItemModels}) and asks here for the list. Render thread only.
 *
 * @param <M> the model type, compared by identity: a resource reload bakes new models and {@link #clear} forgets the old ones
 */
public final class ModelLists<M> {

	/** Where display list ids come from and go back to. */
	public interface Lists {
		int allocate();

		void delete(int id);
	}

	private static final int[] NONE = new int[0];

	/** The lists of one model: a few colours at most, so two small arrays. */
	private static final class Entry {
		final int[] tintIndices;
		int[] colors = new int[2];
		int[] ids = new int[2];
		int size;

		Entry(int[] tintIndices) {
			this.tintIndices = tintIndices;
		}

		int find(int color) {
			for (int i = 0; i < size; i++) {
				if (colors[i] == color) {
					return ids[i];
				}
			}
			return 0;
		}

		void add(int color, int id) {
			if (size == colors.length) {
				colors = Arrays.copyOf(colors, size * 2);
				ids = Arrays.copyOf(ids, size * 2);
			}
			colors[size] = color;
			ids[size] = id;
			size++;
		}

		boolean remove(int color) {
			for (int i = 0; i < size; i++) {
				if (colors[i] == color) {
					size--;
					colors[i] = colors[size];
					ids[i] = ids[size];
					return true;
				}
			}
			return false;
		}
	}

	private final Map<M, Entry> entries = new IdentityHashMap<>();
	private final int maxLists;
	private final Lists lists;
	private final Function<M, int[]> tintIndicesOf;
	private int listCount;

	/**
	 * @param maxLists      how many lists may exist at once; past it every list is deleted and the cache starts over
	 * @param tintIndicesOf the distinct tint indices of a model's tinted quads, empty when none is tinted; asked once per model
	 */
	public ModelLists(int maxLists, Lists lists, Function<M, int[]> tintIndicesOf) {
		if (maxLists < 1) {
			throw new IllegalArgumentException("maxLists must be positive: " + maxLists);
		}
		this.maxLists = maxLists;
		this.lists = Objects.requireNonNull(lists, "lists");
		this.tintIndicesOf = Objects.requireNonNull(tintIndicesOf, "tintIndicesOf");
	}

	/** The distinct tint indices of the model's tinted quads (empty when none), worked out once per model. Do not modify. */
	public int[] tintIndices(M model) {
		return entry(model).tintIndices;
	}

	/**
	 * @return the id of the list to replay when it is built, or minus the id of a new, empty list that the caller must compile now
	 *     (and {@link #forget} if compiling fails)
	 */
	public int lookup(M model, int color) {
		Entry entry = entry(model);
		int id = entry.find(color);
		if (id != 0) {
			return id;
		}
		if (listCount >= maxLists) {
			int[] tints = entry.tintIndices;
			clear();
			entry = new Entry(tints);
			entries.put(model, entry);
		}
		id = lists.allocate();
		entry.add(color, id);
		listCount++;
		return -id;
	}

	/** Drops the list of a model in one colour, after it could not be compiled. */
	public void forget(M model, int color) {
		Entry entry = entries.get(model);
		if (entry == null) {
			return;
		}
		int id = entry.find(color);
		if (id != 0 && entry.remove(color)) {
			lists.delete(id);
			listCount--;
		}
	}

	/** Deletes every list: the models were rebaked, or the cache is full. */
	public void clear() {
		for (Entry entry : entries.values()) {
			for (int i = 0; i < entry.size; i++) {
				lists.delete(entry.ids[i]);
			}
		}
		entries.clear();
		listCount = 0;
	}

	/** How many lists exist now. */
	public int listCount() {
		return listCount;
	}

	private Entry entry(M model) {
		Entry entry = entries.get(model);
		if (entry == null) {
			int[] tints = tintIndicesOf.apply(model);
			entry = new Entry(tints == null || tints.length == 0 ? NONE : tints.clone());
			entries.put(model, entry);
		}
		return entry;
	}
}
