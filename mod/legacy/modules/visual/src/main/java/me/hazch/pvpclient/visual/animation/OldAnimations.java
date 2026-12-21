package me.hazch.pvpclient.visual.animation;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.visual.LegacyVisualOptions;

/**
 * 1.7 first-person animations: in 1.8 the held item stops swinging while it is being used (blocking, eating,
 * drawing a bow); 1.7 kept passing the swing progress to the item transform. Visual only, nothing is sent.
 */
public final class OldAnimations {

	/** What the held item is doing, mirrored from the vanilla use action so the rule is testable. */
	public enum Use {
		NONE,
		BLOCK,
		EAT,
		BOW
	}

	private OldAnimations() {
	}

	/** Whether the item keeps swinging while used this way, given which parts of the feature are on. */
	public static boolean swingsWhileUsing(Use use, boolean enabled, boolean blockHit, boolean eating, boolean bow) {
		if (!enabled) {
			return false;
		}
		return switch (use) {
			case BLOCK -> blockHit;
			case EAT -> eating;
			case BOW -> bow;
			case NONE -> false;
		};
	}

	public static boolean swingsWhileUsing(Use use) {
		return swingsWhileUsing(use, ClientConfig.get(LegacyVisualOptions.OLD_ANIMATIONS),
			ClientConfig.get(LegacyVisualOptions.OLD_BLOCK_HIT), ClientConfig.get(LegacyVisualOptions.OLD_EATING),
			ClientConfig.get(LegacyVisualOptions.OLD_BOW));
	}

	/**
	 * Whether a visual swing starts now, following vanilla's rule: not while the first half of a swing is still
	 * playing. {@code ticks} is the swing's progress, negative right after one starts.
	 */
	public static boolean canRestartSwing(boolean swinging, int ticks, int duration) {
		return !swinging || ticks >= duration / 2 || ticks < 0;
	}
}
