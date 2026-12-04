package me.hazch.pvpclient.visual.terrain;

import com.google.common.collect.ImmutableMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.atomic.LongAdder;
import me.hazch.pvpclient.visual.shaderpack.blocks.BlockProperties;
import me.hazch.pvpclient.visual.shaderpack.blocks.BlockSelector;
import net.minecraft.block.Block;
import net.minecraft.block.state.BlockState;
import net.minecraft.block.state.property.Property;
import net.minecraft.resource.Identifier;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The number a shader pack's programs see as {@code mc_Entity.x} for each block state: the id its {@code block.properties}
 * gives the state, or, for a state the pack does not list, the block's own number in the game, which is what packs
 * written before {@code block.properties} existed expect.
 *
 * <p>Built once, on the render thread, when the pack is loaded, and then only read: the chunk meshers read it from their own
 * threads. The table is replaced as a whole, never changed, and held in a {@code volatile} field so a mesher sees either the
 * old one or the new one.
 */
public final class BlockIdTable {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Visual");
	private static final int MAX_NAMES_LOGGED = 12;
	/** Nothing is published: every state has the block's own number. */
	private static final IdentityHashMap<BlockState, Integer> EMPTY = new IdentityHashMap<>();

	private static volatile IdentityHashMap<BlockState, Integer> published = EMPTY;
	/**
	 * True from the start until the pack has said what its ids are, or that it has none: the blocks meshed meanwhile are counted,
	 * which is all that "awaiting" is for. Counting stops for good once it is false, so the hot path does not pay for it.
	 */
	private static volatile boolean awaiting = true;
	/** Blocks meshed while a pack was asked for but its ids were not there yet. */
	private static final LongAdder MESHED_EARLY = new LongAdder();

	private BlockIdTable() {
	}

	/** The id of {@code state} for the pack's programs. Safe to call from any thread. */
	public static int idOf(BlockState state) {
		Integer mapped = published.get(state);
		if (mapped != null) {
			return mapped;
		}
		if (awaiting) {
			MESHED_EARLY.increment();
		}
		return Block.getId(state.getBlock());
	}

	/**
	 * Makes {@code properties} the ids in use. Names that are not blocks of this version are left out; a line in the log says
	 * how many and which.
	 */
	public static void publish(String packName, BlockProperties properties) {
		Map<BlockState, Integer> built = new IdentityHashMap<>();
		TreeSet<String> unknown = new TreeSet<>();
		int selectorsUsed = 0;
		Map<String, Block> byName = blocksByName();
		for (int id : properties.ids()) {
			for (BlockSelector selector : properties.selectorsOf(id)) {
				if (!assign(selector, id, byName, built)) {
					unknown.add(describe(selector));
				} else {
					selectorsUsed++;
				}
			}
		}
		IdentityHashMap<BlockState, Integer> table = new IdentityHashMap<>(built);
		published = table.isEmpty() ? EMPTY : table;
		awaiting = false;
		long early = MESHED_EARLY.sumThenReset();
		LOGGER.info("Shader pack {}: {} block states have ids from its block.properties ({} entries used, {} are not blocks of this version)",
			packName, table.size(), selectorsUsed, unknown.size());
		if (!unknown.isEmpty()) {
			List<String> shown = new ArrayList<>(unknown).subList(0, Math.min(unknown.size(), MAX_NAMES_LOGGED));
			LOGGER.debug("Shader pack {}: block.properties names with no block here: {}", packName, shown);
		}
		if (early > 0) {
			LOGGER.warn("Shader pack {}: {} blocks were meshed before the pack's block ids were ready; rebuild the chunks (F3+A)",
				packName, early);
		}
	}

	/** Back to the blocks' own numbers: the pack is turned off, or has no geometry programs that read them. */
	public static void clear() {
		published = EMPTY;
		awaiting = false;
		MESHED_EARLY.reset();
	}

	/** Gives {@code id} to every state the selector means; false if it means no block of this version. */
	private static boolean assign(BlockSelector selector, int id, Map<String, Block> byName, Map<BlockState, Integer> into) {
		Block block;
		if (selector.isLegacy()) {
			block = Block.byId(selector.legacyId());
			if (Block.getId(block) != selector.legacyId()) {
				return false;
			}
		} else {
			block = byName.get(selector.namespace() + ":" + selector.name());
			if (block == null) {
				return false;
			}
		}
		for (BlockState state : block.stateDefinition().all()) {
			boolean matches = selector.isLegacy()
				? selector.matchesLegacy(selector.legacyId(), block.getMetadataFromState(state)) && selector.matchesValues(valuesOf(state))
				: selector.matchesValues(valuesOf(state));
			if (matches) {
				into.put(state, id);
			}
		}
		return true;
	}

	private static Map<String, Block> blocksByName() {
		Map<String, Block> byName = new HashMap<>();
		for (Block block : Block.REGISTRY) {
			Identifier key = Block.REGISTRY.getKey(block);
			if (key != null) {
				byName.putIfAbsent(key.getNamespace() + ":" + key.getPath(), block);
			}
		}
		return byName;
	}

	/** Property name to the name of the state's value, as {@code block.properties} writes them ({@code half=lower}). */
	@SuppressWarnings({"rawtypes", "unchecked"})
	private static Map<String, String> valuesOf(BlockState state) {
		ImmutableMap<Property, Comparable> values = state.values();
		Map<String, String> named = new HashMap<>();
		for (Map.Entry<Property, Comparable> entry : values.entrySet()) {
			named.put(entry.getKey().getName(), String.valueOf(entry.getKey().getName(entry.getValue())).toLowerCase(java.util.Locale.ROOT));
		}
		return named;
	}

	private static String describe(BlockSelector selector) {
		return selector.isLegacy() ? selector.legacyId() + (selector.meta() == BlockSelector.ANY ? "" : ":" + selector.meta())
			: selector.namespace() + ":" + selector.name();
	}
}
