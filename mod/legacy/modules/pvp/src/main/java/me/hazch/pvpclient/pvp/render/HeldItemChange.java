package me.hazch.pvpclient.pvp.render;

/**
 * When the held item should play the lower/raise ("re-equip") animation.
 *
 * <p>Vanilla 1.8.9 compares count, metadata and NBT, so the sword dips every time it loses durability on a
 * hit and blocks dip on every placement while bridging. Like 1.9+, only a different item, a different
 * hotbar slot or a different variant of a non-damageable item counts as a change.
 */
public final class HeldItemChange {

	private HeldItemChange() {
	}

	/**
	 * @param damageable for damageable items metadata is durability, for the rest it is the variant
	 */
	public static boolean requiresReequip(boolean sameItem, boolean sameSlot, boolean damageable, boolean sameMetadata) {
		return !sameItem || !sameSlot || (!damageable && !sameMetadata);
	}
}
