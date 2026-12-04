package me.hazch.pvpclient.visual.shaderpack.expression;

import java.util.Map;
import java.util.OptionalInt;

/**
 * The names a pack's expressions use for biomes ({@code BIOME_SWAMP}) and the numbers of those biomes in Minecraft 1.8.9. Both the
 * old names and the ones of newer versions are known; a biome that does not exist in 1.8.9 has no number.
 */
final class Biomes {

	private static final String PREFIX = "BIOME_";

	private static final Map<String, Integer> IDS = Map.ofEntries(
		Map.entry("OCEAN", 0), Map.entry("PLAINS", 1), Map.entry("DESERT", 2),
		Map.entry("EXTREME_HILLS", 3), Map.entry("MOUNTAINS", 3),
		Map.entry("FOREST", 4), Map.entry("TAIGA", 5), Map.entry("SWAMP", 6), Map.entry("SWAMPLAND", 6),
		Map.entry("RIVER", 7), Map.entry("NETHER", 8), Map.entry("HELL", 8), Map.entry("THE_END", 9), Map.entry("SKY", 9),
		Map.entry("FROZEN_OCEAN", 10), Map.entry("FROZEN_RIVER", 11),
		Map.entry("ICE_PLAINS", 12), Map.entry("SNOWY_TUNDRA", 12), Map.entry("ICE_MOUNTAINS", 13), Map.entry("SNOWY_MOUNTAINS", 13),
		Map.entry("MUSHROOM_ISLAND", 14), Map.entry("MUSHROOM_FIELDS", 14),
		Map.entry("MUSHROOM_ISLAND_SHORE", 15), Map.entry("MUSHROOM_FIELD_SHORE", 15),
		Map.entry("BEACH", 16), Map.entry("DESERT_HILLS", 17),
		Map.entry("FOREST_HILLS", 18), Map.entry("WOODED_HILLS", 18), Map.entry("TAIGA_HILLS", 19),
		Map.entry("EXTREME_HILLS_EDGE", 20), Map.entry("MOUNTAIN_EDGE", 20),
		Map.entry("JUNGLE", 21), Map.entry("JUNGLE_HILLS", 22), Map.entry("JUNGLE_EDGE", 23),
		Map.entry("DEEP_OCEAN", 24), Map.entry("STONE_BEACH", 25), Map.entry("STONE_SHORE", 25),
		Map.entry("COLD_BEACH", 26), Map.entry("SNOWY_BEACH", 26),
		Map.entry("BIRCH_FOREST", 27), Map.entry("BIRCH_FOREST_HILLS", 28),
		Map.entry("ROOFED_FOREST", 29), Map.entry("DARK_FOREST", 29),
		Map.entry("COLD_TAIGA", 30), Map.entry("SNOWY_TAIGA", 30), Map.entry("COLD_TAIGA_HILLS", 31), Map.entry("SNOWY_TAIGA_HILLS", 31),
		Map.entry("MEGA_TAIGA", 32), Map.entry("GIANT_TREE_TAIGA", 32), Map.entry("MEGA_TAIGA_HILLS", 33),
		Map.entry("GIANT_TREE_TAIGA_HILLS", 33),
		Map.entry("EXTREME_HILLS_PLUS", 34), Map.entry("WOODED_MOUNTAINS", 34),
		Map.entry("SAVANNA", 35), Map.entry("SAVANNA_PLATEAU", 36),
		Map.entry("MESA", 37), Map.entry("BADLANDS", 37),
		Map.entry("MESA_PLATEAU_F", 38), Map.entry("WOODED_BADLANDS_PLATEAU", 38),
		Map.entry("MESA_PLATEAU", 39), Map.entry("BADLANDS_PLATEAU", 39),
		Map.entry("SUNFLOWER_PLAINS", 129), Map.entry("DESERT_M", 130), Map.entry("DESERT_LAKES", 130),
		Map.entry("EXTREME_HILLS_M", 131), Map.entry("GRAVELLY_MOUNTAINS", 131),
		Map.entry("FLOWER_FOREST", 132), Map.entry("TAIGA_M", 133), Map.entry("TAIGA_MOUNTAINS", 133),
		Map.entry("SWAMP_HILLS", 134), Map.entry("SWAMPLAND_M", 134),
		Map.entry("ICE_PLAINS_SPIKES", 140), Map.entry("ICE_SPIKES", 140),
		Map.entry("JUNGLE_M", 149), Map.entry("MODIFIED_JUNGLE", 149),
		Map.entry("JUNGLE_EDGE_M", 151), Map.entry("MODIFIED_JUNGLE_EDGE", 151),
		Map.entry("BIRCH_FOREST_M", 155), Map.entry("TALL_BIRCH_FOREST", 155),
		Map.entry("BIRCH_FOREST_HILLS_M", 156), Map.entry("TALL_BIRCH_HILLS", 156),
		Map.entry("ROOFED_FOREST_M", 157), Map.entry("DARK_FOREST_HILLS", 157),
		Map.entry("COLD_TAIGA_M", 158), Map.entry("SNOWY_TAIGA_MOUNTAINS", 158),
		Map.entry("REDWOOD_TAIGA", 160), Map.entry("GIANT_SPRUCE_TAIGA", 160),
		Map.entry("REDWOOD_TAIGA_HILLS", 161), Map.entry("GIANT_SPRUCE_TAIGA_HILLS", 161),
		Map.entry("EXTREME_HILLS_PLUS_M", 162), Map.entry("MODIFIED_GRAVELLY_MOUNTAINS", 162),
		Map.entry("SAVANNA_M", 163), Map.entry("SHATTERED_SAVANNA", 163),
		Map.entry("SAVANNA_PLATEAU_M", 164), Map.entry("SHATTERED_SAVANNA_PLATEAU", 164),
		Map.entry("MESA_BRYCE", 165), Map.entry("ERODED_BADLANDS", 165),
		Map.entry("MESA_PLATEAU_F_M", 166), Map.entry("MODIFIED_WOODED_BADLANDS_PLATEAU", 166),
		Map.entry("MESA_PLATEAU_M", 167), Map.entry("MODIFIED_BADLANDS_PLATEAU", 167));

	private Biomes() {
	}

	/** Whether {@code name} is written like a biome constant, whether or not this version has that biome. */
	static boolean isBiomeName(String name) {
		return name.startsWith(PREFIX);
	}

	/** The number of the biome a constant such as {@code BIOME_SWAMP} names in 1.8.9. */
	static OptionalInt idOf(String name) {
		Integer id = isBiomeName(name) ? IDS.get(name.substring(PREFIX.length())) : null;
		return id == null ? OptionalInt.empty() : OptionalInt.of(id);
	}
}
