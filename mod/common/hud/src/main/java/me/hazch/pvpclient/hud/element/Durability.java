package me.hazch.pvpclient.hud.element;

/** How the armor element writes an item's remaining durability. */
public enum Durability {
	REMAINING,
	PERCENT,
	NONE;

	private static final int PERCENT_FULL = 100;

	/** Text for an item with {@code damage} of {@code maxDamage} used up; empty for {@link #NONE}. */
	public String text(int damage, int maxDamage) {
		int left = Math.max(0, maxDamage - damage);
		return switch (this) {
			case REMAINING -> String.valueOf(left);
			case PERCENT -> maxDamage <= 0 ? "" : left * PERCENT_FULL / maxDamage + "%";
			case NONE -> "";
		};
	}

	/** Green when new, through yellow, to red when about to break; {@code 0xRRGGBB}. */
	public static int color(int damage, int maxDamage) {
		if (maxDamage <= 0) {
			return 0xFFFFFF;
		}
		float left = Math.max(0, Math.min(1, (maxDamage - damage) / (float) maxDamage));
		int red = (int) (255 * Math.min(1, 2 * (1 - left)));
		int green = (int) (255 * Math.min(1, 2 * left));
		return red << 16 | green << 8 | 0x40;
	}

	public static String label(Durability value) {
		return switch (value) {
			case REMAINING -> "Restante";
			case PERCENT -> "Porcentaje";
			case NONE -> "Ocultar";
		};
	}
}
