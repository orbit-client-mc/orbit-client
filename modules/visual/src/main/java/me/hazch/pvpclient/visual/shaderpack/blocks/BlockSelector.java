package me.hazch.pvpclient.visual.shaderpack.blocks;

import java.util.Map;
import java.util.Set;

/**
 * One block a {@code block.properties} line gives an id to: by name ({@code minecraft:double_plant:half=lower}, the
 * namespace and the properties being optional) or, in the old format, by number and metadata ({@code 38:6}, the metadata
 * being optional).
 *
 * @param namespace the mod that owns the block, {@code minecraft} when the line does not say; null for the old format
 * @param name      the block's name; null for the old format
 * @param legacyId  the block's number in the old format; {@link #BY_NAME} when it is given by name
 * @param meta      the metadata in the old format; {@link #ANY} for every state of the block
 * @param properties the values a state must have, each property with the values it may have; empty asks for no property
 */
public record BlockSelector(String namespace, String name, int legacyId, int meta, Map<String, Set<String>> properties) {

	public static final int ANY = -1;
	public static final int BY_NAME = -1;

	public BlockSelector {
		properties = Map.copyOf(properties);
	}

	public static BlockSelector named(String namespace, String name, Map<String, Set<String>> properties) {
		return new BlockSelector(namespace, name, BY_NAME, ANY, properties);
	}

	public static BlockSelector legacy(int id, int meta, Map<String, Set<String>> properties) {
		return new BlockSelector(null, null, id, meta, properties);
	}

	public boolean isLegacy() {
		return legacyId != BY_NAME;
	}

	/** Whether this is about the block called {@code namespace:name}; always false for a selector of the old format. */
	public boolean matchesName(String blockNamespace, String blockName) {
		return !isLegacy() && namespace.equals(blockNamespace) && name.equals(blockName);
	}

	/** Whether this is about the block with number {@code id} in a state with metadata {@code stateMeta}. */
	public boolean matchesLegacy(int id, int stateMeta) {
		return isLegacy() && legacyId == id && (meta == ANY || meta == stateMeta);
	}

	/**
	 * Whether a state with these property values (property name to the name of its value) has every property the selector
	 * asks for with one of the values it allows. A property the selector does not mention can have any value.
	 */
	public boolean matchesValues(Map<String, String> stateValues) {
		for (Map.Entry<String, Set<String>> wanted : properties.entrySet()) {
			String actual = stateValues.get(wanted.getKey());
			if (actual == null || !wanted.getValue().contains(actual)) {
				return false;
			}
		}
		return true;
	}
}
